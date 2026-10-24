package com.levviata.integratedntwiki.shell.desktop;

/** Which surface the shell is on. */
public enum ShellMode {
    /** Drawn by Minecraft inside the game window (the original behaviour); the screen behind it is the game's usual one. */
    MINECRAFT,
    /** Drawn by Minecraft over another screen with no background of its own (opened with F9 over a menu, inventory ...). */
    OVERLAY,
    /** A native desktop window, free to leave the Minecraft window. */
    DESKTOP
}
