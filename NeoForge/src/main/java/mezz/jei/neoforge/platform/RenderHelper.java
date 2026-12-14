package mezz.jei.neoforge.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Either;
import mezz.jei.common.gui.TooltipLayout;
import mezz.jei.common.platform.IPlatformRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.common.Tags;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RenderHelper implements IPlatformRenderHelper {
	@Override
	public boolean shouldRender(MobEffectInstance potionEffect) {
		IClientMobEffectExtensions effectRenderer = IClientMobEffectExtensions.of(potionEffect);
		return effectRenderer.isVisibleInInventory(potionEffect);
	}

	@Override
	public Optional<NativeImage> getMainImage(TextureAtlasSprite sprite) {
		SpriteContents contents = sprite.contents();
		NativeImage[] frames = contents.byMipLevel;
		if (frames.length == 0) {
			return Optional.empty();
		}
		NativeImage frame = frames[0];
		return Optional.ofNullable(frame);
	}

	@Override
	public boolean renderTooltip(
		GuiGraphicsExtractor guiGraphics, List<Either<FormattedText, TooltipComponent>> elements,
		int x, int y, Font font, ItemStack stack, @Nullable ClientTooltipPositioner positioner
	) {
		TooltipLayout layout;
		// GatherComponents lets addons edit the list in place. Keep those edits local to this draw.
		elements = new ArrayList<>(elements);
		if (stack.isEmpty()) {
			var components = ClientHooks.gatherTooltipComponentsFromElements(stack, elements, x, guiGraphics.guiWidth(), guiGraphics.guiHeight(), font);
			layout = new TooltipLayout(components, 1);
		} else {
			// Gather before creating the inventory tooltip so addon edits and cancellation apply to JEI too.
			var event = new RenderTooltipEvent.GatherComponents(stack, guiGraphics.guiWidth(), guiGraphics.guiHeight(), elements, -1);
			NeoForge.EVENT_BUS.post(event);
			if (event.isCanceled()) {
				return false;
			}
			layout = TooltipLayout.create(event.getTooltipElements(), font, stack, event.getMaxWidth(), ClientTooltipComponent::create);
		}
		if (layout.components().isEmpty()) {
			return false;
		}
		var style = stack.get(DataComponents.TOOLTIP_STYLE);
		int titleLines = layout.linesBeforeExtraSpace(stack, positioner);
		if (positioner == null) {
			// NeoForge captures the source stack when scheduling the deferred render events.
			ItemStack previousStack = guiGraphics.tooltipStack;
			guiGraphics.tooltipStack = stack;
			try {
				guiGraphics.setTooltipForNextFrameInternal(font, layout.components(), x, y, DefaultTooltipPositioner.INSTANCE, style, false, titleLines);
			} finally {
				guiGraphics.tooltipStack = previousStack;
			}
		} else {
			guiGraphics.tooltip(font, layout.components(), x, y, positioner, style, titleLines, stack);
		}
		return true;
	}

	@Override
	public Component getName(TagKey<?> tagKey) {
		String tagTranslationKey = Tags.getTagTranslationKey(tagKey);
		return Component.translatableWithFallback(tagTranslationKey, "#" + tagKey.location());
	}

	@Nullable
	@Override
	public TextureAtlasSprite getTextureAtlasSprite(BlockState blockState) {
		Minecraft minecraft = Minecraft.getInstance();
		ModelManager modelManager = minecraft.getModelManager();
		BlockStateModelSet blockStateModelSet = modelManager.getBlockStateModelSet();
		Material.Baked material = blockStateModelSet.getParticleMaterial(blockState, BlockAndTintGetter.EMPTY, BlockPos.ZERO);
		TextureAtlasSprite textureAtlasSprite = material.sprite();
		if (textureAtlasSprite.atlasLocation().equals(MissingTextureAtlasSprite.getLocation())) {
			return null;
		}
		return textureAtlasSprite;
	}

	@Override
	public void blitSprite(GuiGraphicsExtractor guiGraphics, GuiPipeline guiPipeline, TextureAtlasSprite sprite, int textureWidth, int textureHeight, int uPosition, int vPosition, int x, int y, int uWidth, int vHeight) {
		guiGraphics.blitSprite(guiPipeline, sprite, textureWidth, textureHeight, uPosition, vPosition, x, y, uWidth, vHeight, -1);
	}

	@Override
	public void blitNineSlicedSprite(GuiGraphicsExtractor guiGraphics, GuiPipeline guiPipeline, TextureAtlasSprite sprite, GuiSpriteScaling.NineSlice scaling, int xOffset, int yOffset, int width, int height) {
		guiGraphics.blitNineSlicedSprite(guiPipeline, sprite, scaling, xOffset, yOffset, width, height, -1);
	}

	@Override
	public void blitTiledSprite(GuiGraphicsExtractor guiGraphics, GuiPipeline guiPipeline, TextureAtlasSprite sprite, GuiSpriteScaling.Tile scaling, int xOffset, int yOffset, int width, int height, int color) {
		guiGraphics.blitTiledSprite(
			guiPipeline,
			sprite,
			xOffset,
			yOffset,
			width,
			height,
			0,
			0,
			scaling.width(),
			scaling.height(),
			scaling.width(),
			scaling.height(),
			color
		);
	}
}
