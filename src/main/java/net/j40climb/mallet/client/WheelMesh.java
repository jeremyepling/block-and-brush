package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialMesh;
import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;

/** Capture the screen's scale and colors for the deferred GUI pass. */
record WheelMesh(RadialWedge wedge, int face, int rim, double scale) {
    void emit(RadialMesh.Sink sink) {
        RadialMesh.feathered(wedge, face, rim, scale, sink);
    }
}
