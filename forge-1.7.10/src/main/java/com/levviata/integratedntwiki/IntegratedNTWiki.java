package com.levviata.integratedntwiki;

import cpw.mods.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Client-only addon: opens the Nuclear Tech wiki article for whatever the player points at (Forge 1.7.10 entry point). */
@Mod(modid = IntegratedNTWiki.MODID, name = "IntegratedNTWiki", version = "1.1.0", acceptableRemoteVersions = "*")
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogManager.getLogger("IntegratedNTWiki");
}
