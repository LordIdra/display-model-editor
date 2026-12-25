package io.github.lordidra.displaymodeleditor.model

import java.io.IOException
import java.io.UncheckedIOException
import java.nio.charset.StandardCharsets
import java.nio.file.DirectoryStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** File-backed repository using only direct children below [DisplayModelPaths.ROOT]. */
public class FileDisplayModelRepository : DisplayModelRepository {
    private val root: Path = DisplayModelPaths.ROOT
    public override fun listModels(): List<String> {
        val models = withDirectory(root) { stream ->
            stream.mapNotNull { path ->
                val name = path.fileName.toString()
                if (!DisplayModelNames.isValid(name) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    return@mapNotNull null
                }
                if (listVersions(name).isEmpty()) null else name
            }
        } ?: return emptyList()
        return models.sorted()
    }

    public override fun listVersions(modelName: String): List<DisplayModelVersion> {
        DisplayModelNames.requireValid(modelName)
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return emptyList()
        val versions = withDirectory(root.resolve(modelName)) { stream ->
            stream.mapNotNull { path ->
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return@mapNotNull null
                DisplayModelNames.parseVersion(modelName, path.fileName.toString())
            }
        } ?: return emptyList()
        return versions.sortedWith(
            compareBy<DisplayModelVersion> { it.version }
                .thenBy { if (it.language == DisplayModelSourceLanguage.JAVA) 0 else 1 }
        )
    }

    public override fun latest(modelName: String): DisplayModelVersion? =
        DisplayModelNames.latest(listVersions(modelName))

    public override fun nextVersion(modelName: String): Int =
        DisplayModelNames.nextVersion(listVersions(modelName))

    public override fun read(version: DisplayModelVersion): DisplayModelSnapshot {
        val directory = root.resolve(version.modelName)
        check(
            Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) &&
                Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
        ) { "Model directory is not a real directory" }
        val path = directory.resolve(version.fileName)
        check(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            "Model version is not a direct regular file: $path"
        }
        require(Files.size(path) <= DisplayModelSourceCodec.MAX_SOURCE_BYTES.toLong()) {
            "Source file is too large"
        }
        val snapshot = DisplayModelSourceCodec.extract(Files.readString(path, StandardCharsets.UTF_8))
        require(snapshot.name == version.modelName) {
            "Snapshot name ${snapshot.name} does not match model ${version.modelName}"
        }
        return snapshot
    }

    public override fun save(snapshot: DisplayModelSnapshot, renderer: DisplayModelSourceRenderer): DisplayModelVersion {
        DisplayModelContract.validate(snapshot)
        var candidate = nextVersion(snapshot.name)
        while (true) {
            val version = DisplayModelVersion(snapshot.name, candidate, renderer.language)
            val source = embeddedSource(snapshot, version, renderer)
            val directory = prepareModelDirectory(snapshot.name)
            val path = directory.resolve(version.fileName)
            val output = try {
                Files.newOutputStream(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            } catch (exception: FileAlreadyExistsException) {
                candidate = increment(candidate)
                continue
            }
            try {
                output.use { it.write(source.toByteArray(StandardCharsets.UTF_8)) }
                check(read(version) == snapshot) { "Saved snapshot did not round-trip" }
                return version
            } catch (exception: Throwable) {
                try {
                    Files.deleteIfExists(path)
                } catch (cleanup: IOException) {
                    exception.addSuppressed(cleanup)
                }
                throw exception
            }
        }
    }

    private fun embeddedSource(
        snapshot: DisplayModelSnapshot,
        version: DisplayModelVersion,
        renderer: DisplayModelSourceRenderer
    ): String {
        val rendered = renderer.render(snapshot, version.version)
        val firstLine = rendered.substringBefore('\n').removeSuffix("\r")
        val source = if (firstLine.startsWith(DisplayModelSourceCodec.PREFIX)) {
            require('\r' !in rendered) { "Renderer output must use LF line endings" }
            rendered
        } else {
            DisplayModelSourceCodec.embed(rendered, snapshot)
        }
        require(DisplayModelSourceCodec.extract(source) == snapshot) {
            "Renderer embedded snapshot does not match the requested snapshot"
        }
        return source
    }

    private fun prepareModelDirectory(modelName: String): Path {
        if (Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            check(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) { "Model root is not a real directory" }
        } else {
            Files.createDirectories(root)
            check(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) { "Model root is not a real directory" }
        }
        val directory = root.resolve(modelName)
        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            check(Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                "Model directory is not a real directory"
            }
        } else {
            try {
                Files.createDirectory(directory)
            } catch (_: FileAlreadyExistsException) {
                // Recheck below in case another writer won the race.
            }
            check(Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                "Model directory is not a real directory"
            }
        }
        return directory
    }

    private fun increment(candidate: Int): Int {
        check(candidate < Int.MAX_VALUE) { "No model versions remain" }
        return candidate + 1
    }

    private fun <T> withDirectory(path: Path, block: (DirectoryStream<Path>) -> T): T? {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS) ||
            !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
        ) return null
        return try {
            Files.newDirectoryStream(path).use(block)
        } catch (_: NoSuchFileException) {
            null
        } catch (exception: IOException) {
            throw UncheckedIOException(exception)
        }
    }
}
