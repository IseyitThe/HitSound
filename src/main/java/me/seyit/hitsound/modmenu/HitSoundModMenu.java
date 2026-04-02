package me.seyit.hitsound.modmenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import me.seyit.hitsound.config.HitSoundConfigScreen;

public final class HitSoundModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return HitSoundConfigScreen::create;
    }
}
