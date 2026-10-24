package com.levviata.integratedntwiki;

import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Client-only addon: opens the Nuclear Tech wiki article for whatever the player points at (Cleanroom 1.12.2 entry point). */
@Mod(modid = IntegratedNTWiki.MODID, name = "@{MOD_NAME}", version = "@{MOD_VERSION}", clientSideOnly = true)
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogManager.getLogger("IntegratedNTWiki");
}
