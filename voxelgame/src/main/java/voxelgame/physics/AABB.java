package voxelgame.physics;

/** Mutable axis-aligned box. Instances are pooled/reused on hot paths to avoid per-frame garbage. */
public final class AABB {
    public float minX, minY, minZ, maxX, maxY, maxZ;

    public AABB() {}

    public AABB(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        set(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public AABB set(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        this.minX = minX; this.minY = minY; this.minZ = minZ;
        this.maxX = maxX; this.maxY = maxY; this.maxZ = maxZ;
        return this;
    }

    public AABB set(AABB o) { return set(o.minX, o.minY, o.minZ, o.maxX, o.maxY, o.maxZ); }

    /** Sets this to {@code o} translated by (x, y, z). */
    public AABB setOffset(AABB o, float x, float y, float z) {
        return set(o.minX + x, o.minY + y, o.minZ + z, o.maxX + x, o.maxY + y, o.maxZ + z);
    }

    public AABB offset(float x, float y, float z) {
        minX += x; minY += y; minZ += z; maxX += x; maxY += y; maxZ += z;
        return this;
    }

    /** Grows the box in the direction of motion so it covers the whole swept volume. */
    public AABB expandTowards(float dx, float dy, float dz) {
        if (dx < 0) minX += dx; else maxX += dx;
        if (dy < 0) minY += dy; else maxY += dy;
        if (dz < 0) minZ += dz; else maxZ += dz;
        return this;
    }

    public boolean intersects(AABB o) {
        return o.maxX > minX && o.minX < maxX
            && o.maxY > minY && o.minY < maxY
            && o.maxZ > minZ && o.minZ < maxZ;
    }

    /** Limits movement {@code dx} of {@code mover} so it does not enter this (static) box. */
    public float clipX(AABB mover, float dx) {
        if (mover.maxY <= minY || mover.minY >= maxY || mover.maxZ <= minZ || mover.minZ >= maxZ) return dx;
        if (dx > 0 && mover.maxX <= minX) dx = Math.min(dx, minX - mover.maxX);
        else if (dx < 0 && mover.minX >= maxX) dx = Math.max(dx, maxX - mover.minX);
        return dx;
    }

    public float clipY(AABB mover, float dy) {
        if (mover.maxX <= minX || mover.minX >= maxX || mover.maxZ <= minZ || mover.minZ >= maxZ) return dy;
        if (dy > 0 && mover.maxY <= minY) dy = Math.min(dy, minY - mover.maxY);
        else if (dy < 0 && mover.minY >= maxY) dy = Math.max(dy, maxY - mover.minY);
        return dy;
    }

    public float clipZ(AABB mover, float dz) {
        if (mover.maxX <= minX || mover.minX >= maxX || mover.maxY <= minY || mover.minY >= maxY) return dz;
        if (dz > 0 && mover.maxZ <= minZ) dz = Math.min(dz, minZ - mover.maxZ);
        else if (dz < 0 && mover.minZ >= maxZ) dz = Math.max(dz, maxZ - mover.minZ);
        return dz;
    }

    @Override public String toString() {
        return "AABB[" + minX + "," + minY + "," + minZ + " -> " + maxX + "," + maxY + "," + maxZ + "]";
    }
}
