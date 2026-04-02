package me.seyit.hitsound.config;

import me.seyit.hitsound.manager.HitSoundManager;
import me.seyit.hitsound.mixin.ScreenAccessor;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public final class HitSoundConfigScreen {
    private static final String DISABLED_VALUE = "";

    private HitSoundConfigScreen() {
    }

    public static Screen create(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(Text.literal("HitSound"))
            .setSavingRunnable(HitSoundManager::saveConfig)
            .setAfterInitConsumer(screen -> ((ScreenAccessor) screen).hitsound$addDrawableChild(
                ButtonWidget.builder(Text.literal("Open Folder"), button -> HitSoundManager.openHitSoundFolder())
                    .dimensions(screen.width - 116, 8, 108, 20)
                    .build()
            ));

        ConfigCategory general = builder.getOrCreateCategory(Text.literal("General"));
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        List<String> selections = new ArrayList<>();
        selections.add(DISABLED_VALUE);
        selections.addAll(HitSoundManager.getAvailableSoundIds());

        String currentValue = HitSoundManager.isValidSelection(HitSoundManager.getSelectedSoundId())
            ? HitSoundManager.getSelectedSoundId()
            : DISABLED_VALUE;

        general.addEntry(entryBuilder.startSelector(Text.literal("Selected Sound"), selections.toArray(String[]::new), currentValue)
            .setDefaultValue(DISABLED_VALUE)
            .setNameProvider(value -> Text.literal(value == null || value.isBlank() ? "Disabled" : value))
            .setSaveConsumer(value -> HitSoundManager.setSelectedSoundId(value == null ? DISABLED_VALUE : value))
            .setTooltip(Text.literal("Select the audio file played when you hit another player."))
            .build());

        general.addEntry(entryBuilder.startBooleanToggle(Text.literal("Override Sounds"), HitSoundManager.isOverrideSounds())
            .setDefaultValue(true)
            .setSaveConsumer(HitSoundManager::setOverrideSounds)
            .setYesNoTextSupplier(value -> Text.literal(value ? "Enabled" : "Disabled"))
            .setTooltip(Text.literal("Replace the vanilla player hurt sound instead of layering your custom sound on top."))
            .build());

        general.addEntry(entryBuilder.startFloatField(Text.literal("Volume"), HitSoundManager.getVolume())
            .setDefaultValue(1.0F)
            .setMin(0.0F)
            .setMax(4.0F)
            .setSaveConsumer(HitSoundManager::setVolume)
            .setTooltip(Text.literal("Controls how loud the custom hit sound is."))
            .build());

        general.addEntry(entryBuilder.startFloatField(Text.literal("Pitch"), HitSoundManager.getPitch())
            .setDefaultValue(1.0F)
            .setMin(0.1F)
            .setMax(4.0F)
            .setSaveConsumer(HitSoundManager::setPitch)
            .setTooltip(Text.literal("Controls the playback pitch of the custom hit sound."))
            .build());

        general.addEntry(entryBuilder.startTextDescription(Text.literal("Supported formats: .ogg, .wav, .mp3, .aif, .aiff, .au"))
            .build());

        return builder.build();
    }
}
