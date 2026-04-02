package me.seyit.hitsound.config;

import me.seyit.hitsound.manager.HitSoundManager;
import me.seyit.hitsound.mixin.ScreenAccessor;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class HitSoundConfigScreen {
    private static final String DISABLED_VALUE = "";

    private HitSoundConfigScreen() {
    }

    public static Screen create(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(Component.literal("HitSound"))
            .setSavingRunnable(HitSoundManager::saveConfig)
            .setAfterInitConsumer(screen -> ((ScreenAccessor) screen).hitsound$addRenderableWidget(
                Button.builder(Component.literal("Open Folder"), button -> HitSoundManager.openHitSoundFolder())
                    .bounds(screen.width - 116, 8, 108, 20)
                    .build()
            ));

        ConfigCategory general = builder.getOrCreateCategory(Component.literal("General"));
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        List<String> selections = new ArrayList<>();
        selections.add(DISABLED_VALUE);
        selections.addAll(HitSoundManager.getAvailableSoundIds());

        String currentValue = HitSoundManager.isValidSelection(HitSoundManager.getSelectedSoundId())
            ? HitSoundManager.getSelectedSoundId()
            : DISABLED_VALUE;

        general.addEntry(entryBuilder.startSelector(Component.literal("Selected Sound"), selections.toArray(String[]::new), currentValue)
            .setDefaultValue(DISABLED_VALUE)
            .setNameProvider(value -> Component.literal(value == null || value.isBlank() ? "Disabled" : value))
            .setSaveConsumer(value -> HitSoundManager.setSelectedSoundId(value == null ? DISABLED_VALUE : value))
            .setTooltip(Component.literal("Select the audio file played when you hit another player."))
            .build());

        general.addEntry(entryBuilder.startBooleanToggle(Component.literal("Override Sounds"), HitSoundManager.isOverrideSounds())
            .setDefaultValue(true)
            .setSaveConsumer(HitSoundManager::setOverrideSounds)
            .setYesNoTextSupplier(value -> Component.literal(value ? "Enabled" : "Disabled"))
            .setTooltip(Component.literal("Replace the vanilla player hurt sound instead of layering your custom sound on top."))
            .build());

        general.addEntry(entryBuilder.startFloatField(Component.literal("Volume"), HitSoundManager.getVolume())
            .setDefaultValue(1.0F)
            .setMin(0.0F)
            .setMax(4.0F)
            .setSaveConsumer(HitSoundManager::setVolume)
            .setTooltip(Component.literal("Controls how loud the custom hit sound is."))
            .build());

        general.addEntry(entryBuilder.startFloatField(Component.literal("Pitch"), HitSoundManager.getPitch())
            .setDefaultValue(1.0F)
            .setMin(0.1F)
            .setMax(4.0F)
            .setSaveConsumer(HitSoundManager::setPitch)
            .setTooltip(Component.literal("Controls the playback pitch of the custom hit sound."))
            .build());

        general.addEntry(entryBuilder.startTextDescription(Component.literal("Supported formats: .ogg, .wav, .mp3, .aif, .aiff, .au"))
            .build());

        return builder.build();
    }
}
