package com.grid2026.util;

import com.badlogic.gdx.graphics.g3d.Attribute;

/**
 * 自訂材質屬性：告訴 {@link GameShader} 這個物件要怎麼上色。
 *
 * <ul>
 *   <li>{@link #LIT}：一般受光（Lambert，同原版 MeshLambertMaterial）。</li>
 *   <li>{@link #UNLIT}：不受光（同原版 MeshBasicMaterial，例如路面白線）。</li>
 *   <li>{@link #SKY}：天空球：依高度在地平線色與天頂色之間漸層，不加霧。</li>
 * </ul>
 */
public final class ShadeAttribute extends Attribute {
    public static final String ALIAS = "gridShade";
    public static final long TYPE = register(ALIAS);

    public static final int LIT = 0;
    public static final int UNLIT = 1;
    public static final int SKY = 2;

    public final int mode;

    public ShadeAttribute(int mode) {
        super(TYPE);
        this.mode = mode;
    }

    public static ShadeAttribute unlit() {
        return new ShadeAttribute(UNLIT);
    }

    public static ShadeAttribute sky() {
        return new ShadeAttribute(SKY);
    }

    @Override
    public Attribute copy() {
        return new ShadeAttribute(mode);
    }

    @Override
    public int hashCode() {
        return 977 * super.hashCode() + mode;
    }

    @Override
    public int compareTo(Attribute o) {
        if (type != o.type) return type < o.type ? -1 : 1;
        return mode - ((ShadeAttribute) o).mode;
    }
}
