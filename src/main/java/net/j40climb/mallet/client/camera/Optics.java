// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.camera;

import net.minecraft.resources.Identifier;
//? if <26.3 {
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
//?}

import java.lang.reflect.Method;

public final class Optics {
    private static boolean failed;

    private Optics() {}

    static boolean supported() {
        return !failed && !Iris.shadersEnabled();
    }

    //? if >=26.3 {
    /*private static final Identifier EFFECT = Identifier.fromNamespaceAndPath("builders_workshop", "camera_grayscale");

    // Minecraft clears the request list every update and owns compilation, failure and reload.
    public static void request(java.util.List<Identifier> requested, java.util.List<Identifier> unavailable) {
        failed = unavailable.contains(EFFECT);
        if (ArchitectsCamera.active() && ArchitectsCamera.grayscale() && supported()) requested.add(EFFECT);
    }
    *///?} else if >=26.1 {
    private static final Identifier EFFECT = Identifier.fromNamespaceAndPath("builders_workshop", "camera_grayscale");

    public static void apply(com.mojang.blaze3d.resource.GraphicsResourceAllocator resources) {
        if (!ArchitectsCamera.active()) {
            failed = false;
            return;
        }
        if (!ArchitectsCamera.grayscale() || !supported()) return;
        var client = Minecraft.getInstance();
        try {
            PostChain chain = client.getShaderManager().getPostChain(EFFECT, java.util.Set.of(PostChain.MAIN_TARGET_ID));
            if (chain == null) throw new IllegalStateException("Missing camera grayscale effect");
            chain.process(client.getMainRenderTarget(), resources);
        } catch (RuntimeException e) {
            fail(e);
        }
    }
    //?} else {
    /*private static final Identifier EFFECT = Identifier.fromNamespaceAndPath("builders_workshop", "shaders/post/camera_grayscale.json");
    private static PostChain chain;

    public static void reset() {
        if (chain != null) chain.close();
        chain = null;
        failed = false;
    }

    public static void apply() {
        if (!ArchitectsCamera.active()) {
            if (chain != null || failed) reset();
            return;
        }
        if (!ArchitectsCamera.grayscale() || !supported()) return;
        var client = Minecraft.getInstance();
        var target = client.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(client.getTextureManager(), client.getResourceManager(), target, EFFECT);
                chain.resize(target.width, target.height);
            }
            chain.process(0);
        } catch (java.io.IOException | RuntimeException e) {
            fail(e);
        } finally {
            target.bindWrite(true);
        }
    }
    *///?}
    //? if <26.3 {
    private static void fail(Exception exception) {
        failed = true;
        org.slf4j.LoggerFactory.getLogger(Optics.class).warn("Grayscale unavailable, using clear optics", exception);
    }
    //?}

    private static final class Iris {
        static final Method API;
        static final Method ENABLED;

        static {
            Method api = null;
            Method enabled = null;
            try {
                Class<?> iris = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = iris.getMethod("getInstance");
                enabled = iris.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
            API = api;
            ENABLED = enabled;
        }

        static boolean shadersEnabled() {
            if (API == null) return false;
            if (ENABLED == null) return true;
            try {
                return Boolean.TRUE.equals(ENABLED.invoke(API.invoke(null)));
            } catch (ReflectiveOperationException | LinkageError e) {
                return true;
            }
        }
    }
}
