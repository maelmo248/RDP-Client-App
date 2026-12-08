package com.example.rdpclient.rdp

import android.view.KeyEvent

/** Codes de touches virtuelles Windows (VK_*) et correspondance depuis les touches Android. */
object Vk {
    const val BACK = 0x08
    const val TAB = 0x09
    const val RETURN = 0x0D
    const val PAUSE = 0x13
    const val CAPITAL = 0x14
    const val ESCAPE = 0x1B
    const val SPACE = 0x20
    const val PRIOR = 0x21
    const val NEXT = 0x22
    const val END = 0x23
    const val HOME = 0x24
    const val LEFT = 0x25
    const val UP = 0x26
    const val RIGHT = 0x27
    const val DOWN = 0x28
    const val SNAPSHOT = 0x2C
    const val INSERT = 0x2D
    const val DELETE = 0x2E
    const val KEY_0 = 0x30
    const val KEY_A = 0x41
    const val LWIN = 0x5B
    const val RWIN = 0x5C
    const val APPS = 0x5D
    const val F1 = 0x70
    const val LSHIFT = 0xA0
    const val RSHIFT = 0xA1
    const val LCONTROL = 0xA2
    const val RCONTROL = 0xA3
    const val LMENU = 0xA4
    const val RMENU = 0xA5

    /** Touche Android -> VK Windows (0 si inconnue). */
    fun fromAndroid(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_DEL -> BACK
        KeyEvent.KEYCODE_FORWARD_DEL -> DELETE
        KeyEvent.KEYCODE_TAB -> TAB
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> RETURN
        KeyEvent.KEYCODE_ESCAPE -> ESCAPE
        KeyEvent.KEYCODE_SPACE -> SPACE
        KeyEvent.KEYCODE_DPAD_LEFT -> LEFT
        KeyEvent.KEYCODE_DPAD_UP -> UP
        KeyEvent.KEYCODE_DPAD_RIGHT -> RIGHT
        KeyEvent.KEYCODE_DPAD_DOWN -> DOWN
        KeyEvent.KEYCODE_MOVE_HOME -> HOME
        KeyEvent.KEYCODE_MOVE_END -> END
        KeyEvent.KEYCODE_PAGE_UP -> PRIOR
        KeyEvent.KEYCODE_PAGE_DOWN -> NEXT
        KeyEvent.KEYCODE_INSERT -> INSERT
        KeyEvent.KEYCODE_SYSRQ -> SNAPSHOT
        KeyEvent.KEYCODE_BREAK -> PAUSE
        KeyEvent.KEYCODE_CAPS_LOCK -> CAPITAL
        KeyEvent.KEYCODE_MENU -> APPS
        KeyEvent.KEYCODE_SHIFT_LEFT -> LSHIFT
        KeyEvent.KEYCODE_SHIFT_RIGHT -> RSHIFT
        KeyEvent.KEYCODE_CTRL_LEFT -> LCONTROL
        KeyEvent.KEYCODE_CTRL_RIGHT -> RCONTROL
        KeyEvent.KEYCODE_ALT_LEFT -> LMENU
        KeyEvent.KEYCODE_ALT_RIGHT -> RMENU
        KeyEvent.KEYCODE_META_LEFT -> LWIN
        KeyEvent.KEYCODE_META_RIGHT -> RWIN
        in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> F1 + (keyCode - KeyEvent.KEYCODE_F1)
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> KEY_A + (keyCode - KeyEvent.KEYCODE_A)
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> KEY_0 + (keyCode - KeyEvent.KEYCODE_0)
        else -> 0
    }

    /** Caractère -> VK (lettres et chiffres seulement), utile pour Ctrl+C, Win+R, etc. */
    fun fromChar(c: Char): Int = when (c) {
        in 'a'..'z' -> KEY_A + (c - 'a')
        in 'A'..'Z' -> KEY_A + (c - 'A')
        in '0'..'9' -> KEY_0 + (c - '0')
        ' ' -> SPACE
        else -> 0
    }

    fun isModifier(vk: Int) = vk in LSHIFT..RMENU || vk == LWIN || vk == RWIN
}

/** Modificateurs "collants" activés depuis la barre de touches (un seul appui). */
object StickyMod {
    const val CTRL = 1
    const val ALT = 2
    const val WIN = 4
    const val SHIFT = 8
}
