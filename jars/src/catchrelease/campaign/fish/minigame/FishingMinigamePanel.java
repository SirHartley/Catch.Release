package catchrelease.campaign.fish.minigame;

import catchrelease.achievements.Achievements;
import catchrelease.config.FishingSounds;
import catchrelease.config.PlayerSettings;
import catchrelease.config.Setting;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.campaign.fish.crab.CrabWares;
import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.data.FishLogEntry;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.fisherman.FishermanBycatch;
import catchrelease.campaign.fish.items.FishItems;
import catchrelease.campaign.fish.fisherman.chain.TreasureRumour;
import catchrelease.campaign.fish.treasure.MinigameTreasure;
import catchrelease.campaign.fish.treasure.TreasureAward;
import catchrelease.campaign.fish.treasure.TreasureRoller;
import catchrelease.rendering.helper.Disc;
import catchrelease.helper.loading.SpriteLoader;
import catchrelease.rendering.helper.RoundedBorder;
import catchrelease.rendering.plugins.WarpGrid;
import catchrelease.rendering.plugins.ChromaticAberrationOverlay;
import catchrelease.campaign.fish.legendary.MantaFormationModule;
import catchrelease.rendering.plugins.WarpedRectRenderer;
import catchrelease.ui.UiKit;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemPlugin;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class FishingMinigamePanel implements CustomUIPanelPlugin {

    protected FishingMinigame minigame;
    protected final ChromaticAberrationOverlay aberration;
    protected final LegendaryScarDisplay scars;
    protected final LessonOverlay lesson;
    protected Listener listener;
    protected FishCatch specimen;
    protected SectorEntityToken where;
    protected FishLogEntry.Method method;
    protected PositionAPI position;
    protected FishingMinigameLayout layout;

    protected boolean reeling = false;
    protected boolean reported = false;
    protected boolean failedSoundPlayed = false;
    protected float lineLoopHeldLevel = 0f;
    protected boolean fishCoveredLastFrame;
    transient protected CatchCelebration celebration;

    transient protected CatchResultPanel result;
    transient protected LootResultPanel lootResult;
    transient protected boolean resultPlaced;
    transient protected CustomPanelAPI frame;
    transient protected CustomPanelAPI fishHover;
    protected final List<TreasureAward> lootAwards = new ArrayList<>();

    protected boolean treasureResolved = false;
    protected final List<MinigameTreasure> soundTreasures = new ArrayList<>();
    protected int soundedPickups;
    protected float endLingerLeft = FishConstants.MINIGAME_END_LINGER;
    protected float jitterTime = 0f;
    transient protected SpriteAPI backgroundSprite;

    transient protected boolean backgroundChecked = false;
    transient protected WarpGrid warp;
    transient protected SpriteAPI moteSprite;

    public interface Listener {

        void onMinigameEnded(boolean caught);
        int onMinigameFailed();
    }

    public FishingMinigamePanel(FishingMinigame minigame, FishCatch specimen, SectorEntityToken where,
                               FishLogEntry.Method method, Listener listener) {
        this.minigame = minigame;
        this.aberration = MantaFormationModule.SPECIES.equals(minigame.getFish().id)
                ? new ChromaticAberrationOverlay() : null;
        this.scars = minigame.getFish().rarity == FishRarity.LEGENDARY
                ? new LegendaryScarDisplay(minigame.getScars()) : null;
        this.lesson = minigame instanceof LessonMinigame game ? new LessonOverlay(game) : null;
        this.specimen = specimen;
        this.where = where;
        this.method = method;
        this.listener = listener;
        this.fishCoveredLastFrame = minigame.isFishInBar();
    }

    public void attachFrame(CustomPanelAPI frame) {
        this.frame = frame;
        if (scars != null) scars.attach(frame);
        if (lesson != null) lesson.attach(frame);
    }

    @Override
    public void positionChanged(PositionAPI position) {
        this.position = position;
    }

    @Override
    public void advance(float amount) {
        if (lesson != null) lesson.advance(amount);
        if (reported) return;
        if (isLessonPaused()) {
            reeling = false;
            return;
        }
        jitterTime += amount;

        getWarp().advance(amount);

        if (minigame.isRunning()) {
            minigame.advance(amount, reeling);
            advanceIndicatorSoundHook();
            advanceTreasureSoundHooks();

            if (minigame.isRunning()) advanceLineSoundLoop(amount);
            return;
        }

        if (minigame.isCaught()) {
            if (scars != null) scars.dispose();
            // only on a win - losing the fish also loses whatever was taken
            resolveTreasure();

            advanceCaught(amount);
            return;
        }

        beginFailure();

        if (scars != null) {
            scars.advance(amount, false);
            return;
        }

        endLingerLeft -= amount;
        if (endLingerLeft > 0f) return;

        end(false);
    }

    protected void beginFailure() {
        if (failedSoundPlayed) return;
        failedSoundPlayed = true;
        Achievements.onLost(minigame.getFish());
        CatchCelebration.playHook(FishConstants.SOUND_FAILED);
        if (scars != null) {
            scars.failed(listener == null ? minigame.getScars() : listener.onMinigameFailed());
        }
    }

    protected void advanceLineSoundLoop(float amount) {
        float fadeTime = reeling
                ? FishConstants.LINE_LOOP_HELD_FADE_IN
                : FishConstants.LINE_LOOP_HELD_FADE_OUT;
        float step = fadeTime <= 0f ? 1f : amount / fadeTime;

        if (reeling) {
            lineLoopHeldLevel = Math.min(1f, lineLoopHeldLevel + step);
        } else {
            lineLoopHeldLevel = Math.max(0f, lineLoopHeldLevel - step);
        }

        float baseVolume = Setting.LOOP_BASE.mult();
        float volumeRange = Setting.LOOP_HELD.mult() - baseVolume;
        float volume = baseVolume + volumeRange * lineLoopHeldLevel;
        if (FishConstants.SOUND_LINE_LOOP.isEmpty() || volume <= 0f) return;

        FishingSounds.playUILoop(FishConstants.SOUND_LINE_LOOP, 1f, volume);
    }

    protected void advanceIndicatorSoundHook() {
        boolean covered = minigame.isFishInBar();

        if (fishCoveredLastFrame && !covered) {
            float pitch = MathUtils.getRandomNumberInRange(
                    FishConstants.SOUND_INDICATOR_PITCH_MIN,
                    FishConstants.SOUND_INDICATOR_PITCH_MAX);
            CatchCelebration.playHook(FishConstants.SOUND_INDICATOR_CROSS, pitch);
        }

        fishCoveredLastFrame = covered;
    }

    protected void advanceTreasureSoundHooks() {
        int taken = minigame.getTakenTreasures().size();
        if (taken > soundedPickups) {
            CatchCelebration.playHook(FishConstants.SOUND_TREASURE_GOT);
        }
        soundedPickups = taken;
        for (MinigameTreasure treasure : minigame.getTreasures()) {
            if (!soundTreasures.contains(treasure)) {
                CatchCelebration.playHook(FishConstants.SOUND_TREASURE_SPAWN);
                break;
            }
        }
        soundTreasures.clear();
        soundTreasures.addAll(minigame.getTreasures());
    }

    protected void advanceCaught(float amount) {
        if (result == null) {
            CatchCelebration.playHook(CrabWares.getActiveCatchSound());
            result = new CatchResultPanel(specimen, where, method);

            // filed beside the species log, after resolveTreasure, so the entry knows its bycatch
            catchrelease.campaign.fish.intel.CatchLogIntel.record(specimen, where, lootAwards);
            catchrelease.campaign.fish.intel.FishRouteIntel.onCatch(specimen);
            catchrelease.campaign.fish.legendary.LegendaryChases.onCatch(specimen);
            catchrelease.campaign.fish.legendary.LegendaryShields.onCatch(specimen);
            Achievements.onCatch(specimen);

            if (!lootAwards.isEmpty()) lootResult = new LootResultPanel(lootAwards);

            // celebration reads its centre off the layout at render time, after the readout has settled
            if (CrabWares.CELEBRATION.isOn()) {
                celebration = new CatchCelebration(minigame.getFish(),
                        minigame.getPresentedColor());
            }
        }

        result.advance(amount);
        if (resultPlaced && fishHover == null) addFishHover();

        // loot tally starts only after the fish tally finishes, so they don't sound-overlap
        if (lootResult != null) {
            // the rain runs from the moment the card is up; only the list waits its turn
            lootResult.advanceBackdrop(amount);

            if (result.isComplete()) lootResult.advance(amount);
        }

        if (celebration != null) celebration.advance(amount);
    }

    protected void resolveTreasure() {
        if (treasureResolved) return;
        treasureResolved = true;

        if (!minigame.getTakenTreasures().isEmpty()) FishermanBycatch.recordFound();

        for (MinigameTreasure treasure : minigame.getTakenTreasures()) {
            lootAwards.add(treasure.golden ? TreasureRumour.awardCompass()
                    : TreasureRoller.award(treasure.rarity, minigame.getTackle().shipTackle));
        }
    }

    public List<PerShipData> getWrecks() {
        List<PerShipData> wrecks = new ArrayList<>();
        for (TreasureAward award : lootAwards) {
            wrecks.addAll(award.wrecks);
        }

        return wrecks;
    }

    protected void end(boolean caught) {
        if (reported) return;
        reported = true;

        if (listener != null) listener.onMinigameEnded(caught);
    }

    @Override
    public void processInput(List<InputEventAPI> events) {
        for (InputEventAPI event : events) {
            if (event.isConsumed()) continue;

            if (result != null) {
                processResultInput(event);
                continue;
            }

            if (scars != null && !minigame.isRunning() && !minigame.isCaught()) {
                if (!event.isRepeat()
                        && (event.isKeyDownEvent() || event.isLMBDownEvent() || event.isRMBDownEvent())) {
                    event.consume();
                    beginFailure();
                    if (scars.canDismiss()) end(false);
                    else scars.skipAnimation();
                }
                continue;
            }

            if (isLessonPaused() && (event.isLMBDownEvent() || event.isLMBUpEvent())) {
                event.consume();
            } else if (event.isLMBDownEvent()) {
                if (!FishConstants.PLAY_LINE_CLICK_ON_RELEASE && minigame.isRunning())
                    CatchCelebration.playHook(FishConstants.SOUND_LINE_CLICK);
                reeling = !minigame.usesToggleLift() || !reeling;
                event.consume();
            } else if (event.isLMBUpEvent()) {
                if (FishConstants.PLAY_LINE_CLICK_ON_RELEASE && minigame.isRunning())
                    CatchCelebration.playHook(FishConstants.SOUND_LINE_CLICK);
                if (!minigame.usesToggleLift()) reeling = false;
                event.consume();
            } else if (event.isKeyDownEvent() && event.getEventValue() == Keyboard.KEY_ESCAPE){
                event.consume();
                // the lesson catch cannot be let go
                if (lesson != null) continue;
                if (minigame.isRunning()) Achievements.onLetGo(minigame.getProgress());
                minigame.setEscaped();
                endLingerLeft = 0f;
            }
        }
    }

    protected boolean isLessonPaused() {
        return minigame instanceof LessonMinigame game && game.isPaused();
    }

    protected void processResultInput(InputEventAPI event) {
        if (lootResult != null && lootResult.processInput(event)) return;

        if (event.isKeyDownEvent() && event.getEventValue() == Keyboard.KEY_ESCAPE) {
            event.consume();
            end(true);
            return;
        }

        if (!event.isKeyDownEvent() && !event.isLMBDownEvent() && !event.isRMBDownEvent()) return;

        event.consume();

        if (isReadoutComplete()) {
            end(true);
        } else {
            result.revealAll();
            if (lootResult != null) lootResult.revealAll();
        }
    }

    protected boolean isReadoutComplete() {
        return result.isComplete() && (lootResult == null || lootResult.isComplete());
    }

    @Override
    public void renderBelow(float alphaMult) {
    }

    @Override
    public void render(float alphaMult) {
        if (position == null) return;

        layout = new FishingMinigameLayout(position);

        renderFrame(layout, alphaMult);
        renderTrack(layout, alphaMult);
        renderBar(layout, alphaMult);
        renderTreasure(layout, alphaMult);
        // The catch is the thing the player must never lose: it wins every overlap on the track.
        renderFish(layout, alphaMult);
        renderMeter(layout, alphaMult);

        // result rendered first so its geometry is settled before the celebration centres on it
        if (result != null) {
            result.render(layout, getFishSprite(), alphaMult);
            resultPlaced = true;
        }
        if (lootResult != null) lootResult.render(layout, alphaMult);
        if (celebration != null) celebration.render(layout, getFishSprite(), alphaMult);
        if (aberration != null && minigame.isRunning()) {
            aberration.renderRegion(position.getX(), position.getY(),
                    position.getWidth(), position.getHeight(), alphaMult * PlayerSettings.effects());
        }
        if (scars != null && !minigame.isCaught()) scars.render(layout, alphaMult);
    }

    public void dispose() {
        if (aberration != null) aberration.dispose();
        if (lesson != null) lesson.dispose();
        if (scars != null) scars.dispose();
        if (frame != null && fishHover != null) frame.removeComponent(fishHover);
        fishHover = null;
        frame = null;
    }

    // the box only has its place after the readout's first render, and components are not added mid-render
    protected void addFishHover() {
        if (frame == null || layout == null || specimen == null) return;

        PositionAPI bounds = frame.getPosition();
        float size = layout.boxSize;
        fishHover = frame.createCustomPanel(size, size, new BaseCustomUIPanelPlugin());
        frame.addComponent(fishHover).inTL(Math.round(layout.boxX - bounds.getX()),
                Math.round(bounds.getY() + bounds.getHeight() - layout.boxY - size));

        // a stack in no cargo: base value instead of a price, no stow hints
        SpecialItemPlugin item = Global.getFactory().createCargoStack(CargoAPI.CargoItemType.SPECIAL,
                FishItems.toItem(specimen), null).getPlugin();
        UiKit.tooltip(frame, fishHover, item.getTooltipWidth(), TooltipMakerAPI.TooltipLocation.LEFT, false,
                tooltip -> item.createTooltip(tooltip, false, null, null));
    }

    protected void renderFrame(FishingMinigameLayout layout, float alphaMult) {
        drawDressing(layout.trackX, layout.trackY, layout.trackWidth, layout.trackHeight, alphaMult);
        drawDressing(layout.meterX, layout.meterY, layout.meterWidth, layout.meterHeight, alphaMult);
    }

    protected void drawDressing(float x, float y, float width, float height, float alphaMult) {
        float inset = FishConstants.MINIGAME_BORDER_INSET;
        float spacing = FishConstants.MINIGAME_BORDER_SPACING;

        // outer drawn first so the bright line lands on top at the corners
        drawBorder(x, y, width, height, inset + spacing,
                Misc.getDarkPlayerColor(), FishConstants.MINIGAME_BORDER_OUTER_ALPHA * alphaMult);

        drawBorder(x, y, width, height, inset,
                Misc.getBrightPlayerColor(), FishConstants.MINIGAME_BORDER_ALPHA * alphaMult);
    }

    protected void drawBorder(float x, float y, float width, float height, float offset,
                              Color color, float alpha) {
        RoundedBorder.draw(
                x - offset,
                y - offset,
                width + offset * 2f,
                height + offset * 2f,
                FishConstants.MINIGAME_BORDER_RADIUS + offset,
                color,
                alpha,
                FishConstants.MINIGAME_BORDER_WIDTH);
    }

    protected void renderTrack(FishingMinigameLayout layout, float alphaMult) {
        // solid black first so the backing reads against the dialog rather than through it
        drawQuad(layout.trackX, layout.trackY, layout.trackWidth, layout.trackHeight,
                Color.BLACK, 0.9f * alphaMult);

        SpriteAPI background = getBackgroundSprite();

        if (background != null) {
            WarpedRectRenderer.render(background, getWarp(),
                    layout.trackX, layout.trackY, layout.trackWidth, layout.trackHeight,
                    Color.WHITE, FishConstants.MINIGAME_TRACK_BG_ALPHA * alphaMult,
                    FishConstants.MINIGAME_TRACK_BG_ZOOM);
        }

        drawVerticalGradient(layout.trackX, layout.trackY, layout.trackWidth, layout.trackHeight,
                Color.BLACK,
                FishConstants.MINIGAME_TRACK_FADE_BOTTOM * alphaMult,
                FishConstants.MINIGAME_TRACK_FADE_TOP * alphaMult);

        drawQuad(layout.trackX, layout.trackY, layout.trackWidth, layout.trackHeight,
                Misc.getDarkPlayerColor(), 0.05f * alphaMult);
    }

    protected SpriteAPI getBackgroundSprite() {
        if (backgroundChecked) return backgroundSprite;
        backgroundChecked = true;

        backgroundSprite = SpriteLoader.getSprite("hs_bg");

        return backgroundSprite;
    }

    protected WarpGrid getWarp() {
        if (warp == null) {
            warp = new WarpGrid(
                    FishConstants.MINIGAME_TRACK_BG_WARP_CELLS,
                    FishConstants.MINIGAME_TRACK_BG_WARP_CELLS,
                    FishConstants.MINIGAME_TRACK_BG_WARP_MIN,
                    FishConstants.MINIGAME_TRACK_BG_WARP_MAX,
                    FishConstants.MINIGAME_TRACK_BG_WARP_RATE);
        }

        return warp;
    }

    protected void renderBar(FishingMinigameLayout layout, float alphaMult) {
        float height = minigame.getBarHeightFraction() * layout.trackHeight;
        float y = layout.getTrackY(minigame.getBarPosition());
        float x = layout.trackX;
        float w = layout.trackWidth;

        boolean holding = minigame.isFishInBar();
        Color color = holding ? Misc.getPositiveHighlightColor() : Misc.getGrayColor();
        float alpha = (holding ? FishConstants.BAR_ALPHA_HOLDING : FishConstants.BAR_ALPHA_EMPTY) * alphaMult;

        float mid = height * 0.5f;
        drawVerticalGradient(x, y, w, mid, color, alpha, alpha * FishConstants.BAR_CENTER_MULT);
        drawVerticalGradient(x, y + mid, w, height - mid, color, alpha * FishConstants.BAR_CENTER_MULT, alpha);

        float inset = FishConstants.BAR_BORDER_INNER_INSET;

        RoundedBorder.draw(x + inset, y + inset, w - inset * 2f, height - inset * 2f,
                FishConstants.BAR_BORDER_RADIUS, Color.BLACK,
                Math.min(1f, alpha * FishConstants.BAR_BORDER_INNER_ALPHA),
                FishConstants.BAR_BORDER_WIDTH);

        RoundedBorder.draw(x, y, w, height, FishConstants.BAR_BORDER_RADIUS, color,
                Math.min(1f, alpha * FishConstants.BAR_BORDER_MULT), FishConstants.BAR_BORDER_WIDTH);
    }

    protected void renderFish(FishingMinigameLayout layout, float alphaMult) {
        if (minigame instanceof MantaMinigame manta) {
            for (FishingMinigame decoy : manta.getDecoys()) renderFish(decoy, layout, alphaMult);
        }
        renderFish(minigame, layout, alphaMult);
    }

    protected void renderFish(FishingMinigame motion, FishingMinigameLayout layout, float alphaMult) {
        float progress = motion.getTellProgress();
        float direction = motion.getTellDirection();

        // jitter and the tell are visual only; the hit position the rules use is unaffected
        float centerX = layout.getTrackCenterX() + getJitter(motion, 0f);
        float centerY = layout.getTrackY(motion.getFishPosition()) + getJitter(motion, 1.7f)
                + getTell(progress, direction, motion.getFish().jitter);

        renderTellFlare(centerX, centerY, progress, alphaMult);
        renderMarker(centerX, centerY, alphaMult);
        renderTellMote(layout, centerX, centerY, progress, direction, alphaMult);
    }

    protected void renderMarker(float centerX, float centerY, float alphaMult) {
        float size = FishConstants.MINIGAME_FISH_ICON_SIZE;

        // Sonar still earns the exact species reveal. The bought profile replaces only the unidentified mote, never the information a fitted head is meant to provide.
        if (!minigame.getTackle().sonar) {
            if (CrabWares.CHICKEN_PROFILE.isOn()) {
                renderChicken(centerX, centerY, size, alphaMult);
            } else {
                renderCatchMote(centerX, centerY, alphaMult);
            }
            return;
        }

        SpriteAPI sprite = getFishSprite();
        if (sprite == null) {
            renderCatchMote(centerX, centerY, alphaMult);
            return;
        }

        sprite.setSize(size, size);
        sprite.setColor(Color.WHITE);
        sprite.setNormalBlend();
        sprite.setAlphaMult(alphaMult);
        sprite.renderAtCenter(centerX, centerY);
    }

    // the fish's own glow flares before a telegraphed move. Flare and mote never move the drawn centre, so the tools do not mirror them
    protected void renderTellFlare(float centerX, float centerY, float progress, float alphaMult) {
        float swell = (float) Math.sin(progress * Math.PI);
        float strength = swell * swell;
        if (strength <= 0f) return;

        float size = FishConstants.MINIGAME_MOTE_HALO_SIZE * (1f + FishConstants.MINIGAME_TELL_FLARE_SWELL * strength);
        renderGlow(centerX, centerY, size, minigame.getPresentedColor(),
                FishConstants.MINIGAME_TELL_FLARE_ALPHA * strength * alphaMult);
    }

    // then a small glow slips off toward the coming move and is gone by the time the fish follows
    protected void renderTellMote(FishingMinigameLayout layout, float centerX, float centerY,
                                  float progress, float direction, float alphaMult) {
        if (direction == 0f || progress <= FishConstants.MINIGAME_TELL_MOTE_START) return;

        float leave = (progress - FishConstants.MINIGAME_TELL_MOTE_START) / (1f - FishConstants.MINIGAME_TELL_MOTE_START);
        float eased = 1f - (1f - leave) * (1f - leave);
        float y = MathUtils.clamp(centerY + direction * FishConstants.MINIGAME_TELL_MOTE_TRAVEL * eased,
                layout.trackY, layout.trackY + layout.trackHeight);
        float alpha = Math.min(1f, leave / 0.15f) * (1f - leave) * (1f - leave)
                * FishConstants.MINIGAME_TELL_MOTE_ALPHA * alphaMult;
        float size = FishConstants.MINIGAME_TELL_MOTE_SIZE * (1f - 0.4f * leave);

        renderGlow(centerX, y, size, minigame.getPresentedColor(), alpha);
        renderGlow(centerX, y, size * 0.3f, Color.WHITE, alpha);
    }

    protected void renderGlow(float x, float y, float size, Color color, float alpha) {
        if (alpha <= 0f) return;

        SpriteAPI sprite = getMoteSprite();
        if (sprite == null) {
            Disc.draw(x, y, size * 0.5f, color, alpha, 0f, true);
            return;
        }

        sprite.setAdditiveBlend();
        sprite.setColor(color);
        sprite.setSize(size, size);
        sprite.setAlphaMult(Math.min(1f, alpha));
        sprite.renderAtCenter(x, y);
    }

    protected void renderChicken(float centerX, float centerY, float size, float alphaMult) {
        SpriteAPI sprite = SpriteLoader.loadSprite(FishConstants.MINIGAME_CHICKEN_ICON);
        if (sprite == null) {
            renderCatchMote(centerX, centerY, alphaMult);
            return;
        }

        Disc.draw(centerX, centerY, FishConstants.MINIGAME_CHICKEN_BACKLIGHT_RADIUS,
                minigame.getPresentedColor(),
                FishConstants.MINIGAME_CHICKEN_BACKLIGHT_ALPHA * alphaMult, 0f, true);

        float scale = Math.min(size / sprite.getWidth(), size / sprite.getHeight());

        sprite.setSize(sprite.getWidth() * scale, sprite.getHeight() * scale);
        sprite.setColor(Color.WHITE);
        sprite.setNormalBlend();
        sprite.setAlphaMult(alphaMult);
        sprite.renderAtCenter(centerX, centerY);
    }

    protected void renderCatchMote(float centerX, float centerY, float alphaMult) {
        SpriteAPI sprite = getMoteSprite();
        Color color = minigame.getPresentedColor();

        if (sprite == null) {
            Disc.draw(centerX, centerY, FishConstants.MINIGAME_MOTE_GLOW_SIZE * 0.5f,
                    color, alphaMult, 0f, true);
            Disc.draw(centerX, centerY, FishConstants.MINIGAME_MOTE_CORE_SIZE * 0.5f,
                    Color.WHITE, alphaMult, alphaMult, false);
            return;
        }

        sprite.setAdditiveBlend();
        sprite.setColor(Color.WHITE);
        sprite.setSize(FishConstants.MINIGAME_MOTE_HALO_SIZE,
                FishConstants.MINIGAME_MOTE_HALO_SIZE);
        sprite.setAlphaMult(FishConstants.MINIGAME_MOTE_HALO_ALPHA * alphaMult);
        sprite.renderAtCenter(centerX, centerY);

        sprite.setColor(color);
        float glowSize = FishConstants.MINIGAME_MOTE_GLOW_SIZE;

        for (int i = 0; i < FishConstants.MINIGAME_MOTE_GLOW_PASSES; i++) {
            sprite.setSize(glowSize, glowSize);
            sprite.setAlphaMult(alphaMult * (i == 0 ? 1f : FishConstants.MINIGAME_MOTE_INNER_ALPHA));
            sprite.renderAtCenter(centerX, centerY);
            glowSize *= FishConstants.MINIGAME_MOTE_GLOW_STEP;
        }

        sprite.setColor(Color.WHITE);
        sprite.setSize(FishConstants.MINIGAME_MOTE_CORE_SIZE,
                FishConstants.MINIGAME_MOTE_CORE_SIZE);
        sprite.setAlphaMult(FishConstants.MINIGAME_MOTE_CORE_ALPHA * alphaMult);
        sprite.renderAtCenter(centerX, centerY);
    }

    protected void renderTreasure(FishingMinigameLayout layout, float alphaMult) {
        for (MinigameTreasure treasure : minigame.getTreasures()) {
            renderTreasure(treasure, layout, alphaMult);
        }
    }

    protected void renderTreasure(MinigameTreasure treasure, FishingMinigameLayout layout, float alphaMult) {
        float centerX = layout.getTrackCenterX();
        float centerY = layout.getTrackY(treasure.position);

        // rarity-colour wash behind the icon so tier reads before the icon does
        Disc.draw(centerX, centerY, FishConstants.TREASURE_ICON_SIZE * 0.9f, treasure.getColor(),
                0.5f * alphaMult, 0f, true);

        SpriteAPI sprite = SpriteLoader.loadSprite(FishConstants.TREASURE_MINIGAME_ICON);
        if (sprite != null) {
            sprite.setSize(FishConstants.TREASURE_ICON_SIZE, FishConstants.TREASURE_ICON_SIZE);
            sprite.setNormalBlend();
            sprite.setAlphaMult(alphaMult);
            sprite.renderAtCenter(centerX, centerY);
        }

        float held = treasure.getHeldFraction();
        if (held > 0f) {
            float from = FishConstants.TREASURE_ICON_SIZE;
            float to = FishConstants.TREASURE_ICON_SIZE * 0.5f * FishConstants.TREASURE_RING_END;

            Disc.drawOutline(centerX, centerY, from + (to - from) * held,
                    treasure.getColor(), alphaMult, 2f);
        }

        renderTreasureClock(treasure, centerX, centerY, alphaMult);
    }

    protected void renderTreasureClock(MinigameTreasure treasure, float centerX, float centerY,
                                       float alphaMult) {
        float width = FishConstants.TREASURE_BAR_WIDTH;
        float height = FishConstants.TREASURE_BAR_HEIGHT;

        float x = centerX - width * 0.5f;
        float y = centerY - FishConstants.TREASURE_ICON_SIZE * 0.5f
                - FishConstants.TREASURE_BAR_GAP - height;

        drawQuad(x, y, width, height, Color.BLACK, 0.6f * alphaMult);
        drawQuad(x, y, width * treasure.getTimeLeft(), height, treasure.getColor(), 0.9f * alphaMult);
    }

    protected void renderMeter(FishingMinigameLayout layout, float alphaMult) {
        drawQuad(layout.meterX, layout.meterY, layout.meterWidth, layout.meterHeight,
                Misc.getDarkPlayerColor(), 0.55f * alphaMult);

        Color color = minigame.getProgress() < FishConstants.MINIGAME_METER_DANGER
                ? Misc.getNegativeHighlightColor()
                : Misc.getPositiveHighlightColor();

        drawQuad(layout.meterX, layout.meterY, layout.meterWidth, minigame.getProgress() * layout.meterHeight,
                color, 0.8f * alphaMult);
    }

    protected float getJitter(FishingMinigame minigame, float offset) {
        float time = (jitterTime + offset) * FishConstants.MINIGAME_FISH_JITTER_SPEED;

        float wobble = (float) (Math.sin(time) * 0.5f
                + Math.sin(time * 1.73f) * 0.3f
                + Math.sin(time * 2.61f) * 0.2f);

        float effort = 1f + Math.abs(minigame.getFishVelocity()) * FishConstants.MINIGAME_FISH_JITTER_EFFORT;
        float swell = (float) Math.sin(minigame.getTellProgress() * Math.PI);
        float calm = 1f - FishConstants.MINIGAME_TELL_CALM * swell * swell;

        return wobble * FishConstants.MINIGAME_FISH_JITTER * minigame.getFish().jitter * effort * calm;
    }

    // a smooth one-sided lean toward the coming move, eased in and out with no corners; FishingParityChecks compares this body with the tools' copy,
    // so it stays brace-free and uses only its arguments
    protected float getTell(float progress, float direction, float jitter) {
        float swell = (float) Math.sin(progress * Math.PI);
        float envelope = swell * swell;
        float pulse = 0.5f - 0.5f * (float) Math.cos(progress * Math.PI * 2f * FishConstants.MINIGAME_TELL_PULSES);
        float reach = FishConstants.MINIGAME_TELL_LEAN + FishConstants.MINIGAME_TELL_PULSE * pulse
                + FishConstants.MINIGAME_TELL_JITTER_SHARE * FishConstants.MINIGAME_FISH_JITTER * jitter;
        return direction * envelope * reach;
    }

    protected SpriteAPI getMoteSprite() {
        if (moteSprite == null) {
            moteSprite = Global.getSettings().getSprite("campaignEntities", "fusion_lamp_glow");
        }

        return moteSprite;
    }

    protected SpriteAPI getFishSprite() {
        FishSpec fish = minigame.getFish();
        if (fish.icon == null || fish.icon.isEmpty()) return null;

        return SpriteLoader.loadSprite(fish.icon);
    }

    protected static void drawVerticalGradient(float x, float y, float width, float height,
                                               Color color, float bottomAlpha, float topAlpha) {
        if (width <= 0f || height <= 0f) return;

        float r = color.getRed() / 255f;
        float g = color.getGreen() / 255f;
        float b = color.getBlue() / 255f;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glColor4f(r, g, b, bottomAlpha);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + width, y);
        GL11.glColor4f(r, g, b, topAlpha);
        GL11.glVertex2f(x + width, y + height);
        GL11.glVertex2f(x, y + height);
        GL11.glEnd();

        GL11.glPopAttrib();
    }

    protected static void drawQuad(float x, float y, float width, float height, Color color, float alpha) {
        if (width <= 0f || height <= 0f) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f, alpha);

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + width, y);
        GL11.glVertex2f(x + width, y + height);
        GL11.glVertex2f(x, y + height);
        GL11.glEnd();

        GL11.glPopAttrib();
    }

    @Override
    public void buttonPressed(Object buttonId) {
    }

    public FishingMinigame getMinigame() {
        return minigame;
    }
}
