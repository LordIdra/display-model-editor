package io.github.lordidra.displaymodeleditor.model

import java.nio.file.Path
import java.nio.file.Paths

public enum class DisplayModelSourceLanguage(public val extension: String) {
    JAVA("java"),
    KOTLIN("kt")
}

public data class DisplayModelVersion(
    val modelName: String,
    val version: Int,
    val language: DisplayModelSourceLanguage
) {
    init {
        DisplayModelNames.requireValid(modelName)
        require(version > 0) { "Model version must be positive" }
    }

    public val fileName: String get() = "${modelName}_$version.${language.extension}"
    public val relativePath: String get() = "$modelName/$fileName"
}

/** Names are lowercase path- and Java/Kotlin-identifier-safe; file versions are positive decimal integers. */
public object DisplayModelNames {
    public const val MAX_NAME_CHARS: Int = 64
    private val NAME = Regex("[a-z][a-z0-9_]{0,63}")
    private val VERSION = Regex("[1-9][0-9]*")

    public fun isValid(name: String): Boolean = NAME.matches(name)

    public fun requireValid(name: String) {
        require(isValid(name)) {
            "Model name must match [a-z][a-z0-9_]{0,63}: $name"
        }
    }

    /** Parses only <name>_<positive-version>.java or .kt; leading zeroes and other files are ignored. */
    public fun parseVersion(modelName: String, fileName: String): DisplayModelVersion? {
        if (!isValid(modelName) || !fileName.startsWith("${modelName}_")) return null
        val extension = fileName.substringAfterLast('.', "")
        val language = DisplayModelSourceLanguage.entries.firstOrNull { it.extension == extension } ?: return null
        val rawVersion = fileName.removePrefix("${modelName}_").removeSuffix(".${language.extension}")
        if (!VERSION.matches(rawVersion)) return null
        val version = rawVersion.toIntOrNull() ?: return null
        return DisplayModelVersion(modelName, version, language)
    }

    /** Versions are shared by Java and Kotlin, so the next export never reuses a number in either format. */
    public fun nextVersion(versions: Collection<DisplayModelVersion>): Int {
        val latest = versions.maxOfOrNull { it.version } ?: return 1
        check(latest < Int.MAX_VALUE) { "No model versions remain" }
        return latest + 1
    }

    /** Highest numeric version wins; a Java/Kotlin tie is deterministically resolved in favor of Java. */
    public fun latest(versions: Collection<DisplayModelVersion>): DisplayModelVersion? =
        versions.maxWithOrNull(
            compareBy<DisplayModelVersion> { it.version }
                .thenBy { if (it.language == DisplayModelSourceLanguage.JAVA) 1 else 0 }
        )
}

public object DisplayModelPaths {
    public const val ROOT_STRING: String = "plugins/display-model-editor/models"
    public val ROOT: Path = Paths.get("plugins", "display-model-editor", "models")

    public fun directory(modelName: String): Path {
        DisplayModelNames.requireValid(modelName)
        return ROOT.resolve(modelName)
    }

    public fun file(version: DisplayModelVersion): Path = directory(version.modelName).resolve(version.fileName)
}
