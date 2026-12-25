package io.github.lordidra.displaymodeleditor

import org.bukkit.entity.Display

fun Display.cycleBillboard(direction: Int = 1): Display.Billboard {
    val billboards = Display.Billboard.entries
    val next = billboards[(billboard.ordinal + direction).mod(billboards.size)]
    setBillboard(next)
    return next
}
