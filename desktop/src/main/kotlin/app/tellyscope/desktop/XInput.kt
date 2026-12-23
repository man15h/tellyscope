// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import app.tellyscope.adb.GamepadReport
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_SHORT
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a controller plugged into (or paired with) the PC is doing, in XInput's terms. */
data class PadState(val buttons: Int, val lt: Int, val rt: Int, val lx: Int, val ly: Int, val rx: Int, val ry: Int)

/** Xbox-style controllers, read through Windows' XInput. */
object XInput {
    private val getState = runCatching {
        val library = SymbolLookup.libraryLookup("xinput1_4.dll", Arena.global())
        Linker.nativeLinker().downcallHandle(library.find("XInputGetState").orElseThrow(), FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS))
    }.getOrNull()

    /** The first controller connected, or null. */
    fun read(): PadState? {
        val call = getState ?: return null
        Arena.ofConfined().use { arena ->
            val s = arena.allocate(16)
            for (index in 0..3) {
                if (call.invokeWithArguments(index, s) as Int != 0) continue
                return PadState(
                    buttons = s.get(JAVA_SHORT, 4).toInt() and 0xFFFF,
                    lt = s.get(JAVA_BYTE, 6).toInt() and 0xFF,
                    rt = s.get(JAVA_BYTE, 7).toInt() and 0xFF,
                    lx = s.get(JAVA_SHORT, 8).toInt(),
                    ly = s.get(JAVA_SHORT, 10).toInt(),
                    rx = s.get(JAVA_SHORT, 12).toInt(),
                    ry = s.get(JAVA_SHORT, 14).toInt(),
                )
            }
        }
        return null
    }

    private const val UP = 0x1
    private const val DOWN = 0x2
    private const val LEFT = 0x4
    private const val RIGHT = 0x8

    /** XInput's bit, then the virtual gamepad's: Start, Back, the sticks' clicks, the shoulders, A, B, X, Y. */
    private val BUTTONS = listOf(
        0x10 to 11, 0x20 to 10, 0x40 to 13, 0x80 to 14, 0x100 to 6, 0x200 to 7,
        0x1000 to 0, 0x2000 to 1, 0x4000 to 3, 0x8000 to 4,
    )

    /** A stick at rest drifts a little; that much is read as the centre. */
    private const val DEAD = 2600

    private fun axis(v: Int) = if (abs(v) < DEAD) 0 else (v * 127 / 32767.0).roundToInt().coerceIn(-127, 127)

    /** The TV's report for [p]; XInput counts up as positive, the TV counts down. */
    fun report(p: PadState) = GamepadReport(
        buttons = BUTTONS.sumOf { (from, to) -> if (p.buttons and from != 0) 1 shl to else 0 },
        hat = GamepadReport.hat(p.buttons and UP != 0, p.buttons and DOWN != 0, p.buttons and LEFT != 0, p.buttons and RIGHT != 0),
        x = axis(p.lx),
        y = -axis(p.ly),
        rx = axis(p.rx),
        ry = -axis(p.ry),
        lt = p.lt,
        rt = p.rt,
    )
}
