package me.seyit.hitsound;

import me.seyit.hitsound.manager.HitSoundManager;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class HitSound implements ClientModInitializer {

    public static final String MOD_ID = "hitsound";
    public static final String DEFAULT_SELECTED_SOUND_ID = "hitsound.wav";
    public static final List<String> BUNDLED_SOUND_IDS = List.of(
        DEFAULT_SELECTED_SOUND_ID,
        "hitsound2.wav"
    );
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        HitSoundManager.initialize();
    }
}
