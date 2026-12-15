package io.github.singlerr.boombox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CelerantBoombox {
    public static final String MOD_ID = "celerant_boombox";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private CelerantBoombox() {
    }

    public static void init() {
        LOGGER.info("Celerant Boombox common init");
    }
}
