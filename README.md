# Flashback POV – Fabric port for Minecraft 1.21.11 (UNTESTED)

Port of Flashback POV 0.6.8 (NeoForge 1.21.1) to **Fabric 1.21.11** with **Flashback 0.39.10+**.

> **Status: written without being able to compile or run it.** It was ported by reading the 1.21.11 sources of
> Flashback, Fabric API, Iris and NeoForge. Expect a few compile errors or log warnings. Send them back and they
> get fixed. Nothing here has been started in a game yet.

## Why Fabric only
NeoForge needs Sinytra Connector to run Flashback. Connector has no 1.21.11 release, and Flashback for 1.21.11 is Fabric only.

## Build
1. Install JDK 21.
2. Download **Flashback for 1.21.11 (Fabric)** from Modrinth. Save it as `libs/flashback.jar`.
3. Run `./gradlew build` (Windows: `gradlew.bat build`).
4. The mod is `build/libs/flashback-pov-fabric-0.7.0-1.21.11.jar`.

No JDK? Put this folder on GitHub and run the "build" workflow in the Actions tab. It downloads Flashback itself.

## Install
Fabric Loader 0.18+, Fabric API, **Flashback**, and this jar in `mods/`.

## What changed from the 1.21.1 version
Minecraft 1.21.6 to 1.21.11 rewrote how the screen is drawn, so the UI capture was redesigned:

| | 1.21.1 | 1.21.11 |
|---|---|---|
| HUD/menu capture | switch OpenGL framebuffer while the HUD draws | the one `GuiRenderer.render` call is pointed at a transparent layer by wrapping `GlCommandEncoder.createRenderPass`, then the layer is read back and composited |
| Blend of the layer | `GlStateManager` blend hook | same hook, `com.mojang.blaze3d.opengl.GlStateManager` |
| Playback of the UI | raw OpenGL quad | `DynamicTexture` drawn with `GuiGraphics.blit` (rows flipped, un-premultiplied on copy) |
| Menu blur on playback | Mojang `PostChain` with recorded radius | `GuiGraphics.blurBeforeThisStratum()` (uses the viewer's own blur setting) |
| Camera, FOV, bobbing | hook on a matrix multiply | computed at the start of `renderLevel` |
| Hands | `MultiBufferSource` | `SubmitNodeCollector` |

Known differences:
- The live HUD under a blurred menu is not blurred while recording (the HUD is in a separate layer). Recording and playback are unaffected.
- The vignette is part of the captured layer instead of being drawn straight onto the game image.
- Playback uses the viewer's menu blur strength, not the recorded one.
- Mod Menu integration was removed. The settings screen is still reachable from Flashback's replay list.

## Things most likely to need a fix (all marked `require = 0`, so they log a warning instead of crashing)
- `GlCommandEncoderMixin` (`createRenderPass`, 5 argument form) and `GuiRendererMixin` (`render`). If either fails, the log says
  "The HUD pass could not be redirected" and no UI is recorded.
- `ScreenMixin` (`renderBlurredBackground`), `BlendMixin` (`_blendFuncSeparate`).
- Compile-time guesses: `GuiGraphics.blurBeforeThisStratum()`, `PauseScreen.showsPauseMenu()`, `DynamicTexture.upload()`,
  `NativeImage.getPointer()`, `TextureManager.release(Identifier)`.
