package com.levviata.integratedntwiki.shell;

import java.util.Locale;

/**
 * Phase 7: which controller family a connected controller is, from the only facts GLFW gives: the SDL-style GUID string
 * ({@code glfwGetJoystickGUID}) and the gamepad name of the mapping that matched it ({@code glfwGetGamepadName}). Pure.
 * <p>
 * The result says <i>how</i> it was decided, and nothing is claimed beyond that evidence:
 * <ul>
 *   <li>{@link Basis#PRODUCT_ID}: the USB vendor and product id are in the GUID and the product is one of the few listed here.
 *       Only then is a model named.</li>
 *   <li>{@link Basis#VENDOR_ID}: the vendor is Sony / Microsoft / Nintendo but the product is not listed: the family's layout is
 *       assumed (a DualShock 4 is a "PlayStation" pad here, not a DualSense; no model is named).</li>
 *   <li>{@link Basis#XINPUT_DRIVER}: the GUID is GLFW's XInput one. Windows gives no vendor id for those, so any pad behind XInput
 *       (a real Xbox pad, a DualSense through a wrapper, a virtual pad) is {@link PadProfile#XBOX}, named only "XInput device".</li>
 *   <li>{@link Basis#NAME}: only the mapping's name was recognisable (weakest evidence).</li>
 *   <li>{@link Basis#NONE}: nothing recognisable: {@link PadProfile#GENERIC}.</li>
 * </ul>
 * The product ids come from SDL's controller sources and public USB id lists; none was checked against hardware by the author.
 */
public final class PadIdentity {
    public enum Basis { PRODUCT_ID, VENDOR_ID, XINPUT_DRIVER, SDL_TYPE, NAME, NONE }

    /** @param model a model name, only when {@code basis} is PRODUCT_ID (or "XInput device"); otherwise null */
    public record Result(PadProfile profile, String model, Basis basis, int vendorId, int productId) {
        /** True when the product itself was recognised (so a model-specific claim, e.g. "DualSense", is backed by evidence). */
        public boolean exactModel() { return basis == Basis.PRODUCT_ID; }

        public String describe() {
            String what = model != null ? model : profile.displayName();
            return what + " (" + switch (basis) {
                case PRODUCT_ID -> String.format("matched by USB id %04x:%04x", vendorId, productId);
                case VENDOR_ID -> String.format("matched by vendor id %04x only; model not confirmed", vendorId);
                case XINPUT_DRIVER -> "behind XInput: no vendor id available";
                case SDL_TYPE -> "matched by SDL's gamepad type only; model not confirmed";
                case NAME -> "matched by its name only";
                case NONE -> "not recognised, generic layout";
            } + ")";
        }
    }

    public static final int VENDOR_SONY = 0x054C, VENDOR_MICROSOFT = 0x045E, VENDOR_NINTENDO = 0x057E;
    private static final String XINPUT_GUID_PREFIX = "78696e707574"; // "xinput" in hex: GLFW's synthesised GUID for XInput pads

    private PadIdentity() {}

    /** @param gamepadName the mapping name from GLFW ("PS5 Controller", ...), may be null; @param guid the 32 hex digit GUID, may be null */
    public static Result identify(String gamepadName, String guid) {
        String g = guid == null ? "" : guid.strip().toLowerCase(Locale.ROOT);
        if (g.startsWith(XINPUT_GUID_PREFIX)) return new Result(PadProfile.XBOX, "XInput device", Basis.XINPUT_DRIVER, 0, 0);
        int[] ids = usbIds(g);
        if (ids != null) {
            Result byIds = byUsbIds(ids[0], ids[1]);
            if (byIds != null) return byIds;
        }
        return byName(gamepadName, ids);
    }

    /** The family (and the model, when the product is listed) of a USB vendor / product id, or null for another maker. */
    private static Result byUsbIds(int vendor, int product) {
        switch (vendor) {
            case VENDOR_SONY -> {
                String m = switch (product) {
                    case 0x0CE6 -> "DualSense";
                    case 0x0DF2 -> "DualSense Edge";
                    default -> null;
                };
                return new Result(PadProfile.PLAYSTATION, m, m != null ? Basis.PRODUCT_ID : Basis.VENDOR_ID, vendor, product);
            }
            case VENDOR_MICROSOFT -> {
                String m = switch (product) {
                    case 0x0B12 -> "Xbox Series controller (USB)";
                    case 0x0B13 -> "Xbox Series controller (Bluetooth)";
                    case 0x02EA -> "Xbox One controller";
                    case 0x028E -> "Xbox 360 controller";
                    default -> null;
                };
                return new Result(PadProfile.XBOX, m, m != null ? Basis.PRODUCT_ID : Basis.VENDOR_ID, vendor, product);
            }
            case VENDOR_NINTENDO -> {
                // only the Switch 2 products are named as such; a Switch 1 pad has the same face layout but is not "Switch 2"
                String m = switch (product) {
                    case 0x2069 -> "Switch 2 Pro Controller";
                    case 0x2066 -> "Joy-Con 2 (right)";
                    case 0x2067 -> "Joy-Con 2 (left)";
                    case 0x2009 -> "Switch Pro Controller (Switch 1)";
                    default -> null;
                };
                return new Result(PadProfile.SWITCH2, m, m != null ? Basis.PRODUCT_ID : Basis.VENDOR_ID, vendor, product);
            }
            default -> { return null; }
        }
    }

    /**
     * SDL 3 (Cleanroom 1.12.2): SDL gives the vendor and product id directly and its own {@code SDL_GamepadType}, which SDL derives from
     * its device tables. The ids are used first (same evidence as the GUID path); the SDL type is the fallback and says which family but
     * never names a model.
     *
     * @param sdlType an {@code SDL_GamepadType} value (see {@link PadRawSdl})
     * @param vendor  {@code SDL_GetGamepadVendor} (0 if unknown), as an unsigned 16-bit value
     * @param product {@code SDL_GetGamepadProduct} (0 if unknown)
     */
    public static Result identifySdl(int sdlType, int vendor, int product, String gamepadName) {
        if (vendor != 0) {
            Result byIds = byUsbIds(vendor, product);
            if (byIds != null) return byIds;
        }
        PadProfile fromType = switch (sdlType) {
            case PadRawSdl.TYPE_XBOX360, PadRawSdl.TYPE_XBOXONE -> PadProfile.XBOX;
            case PadRawSdl.TYPE_PS3, PadRawSdl.TYPE_PS4, PadRawSdl.TYPE_PS5 -> PadProfile.PLAYSTATION;
            case PadRawSdl.TYPE_SWITCH_PRO, PadRawSdl.TYPE_SWITCH_JOYCON_LEFT, PadRawSdl.TYPE_SWITCH_JOYCON_RIGHT, PadRawSdl.TYPE_SWITCH_JOYCON_PAIR -> PadProfile.SWITCH2;
            default -> null;
        };
        if (fromType != null) return new Result(fromType, null, Basis.SDL_TYPE, vendor, product);
        return byName(gamepadName, vendor == 0 ? null : new int[]{vendor, product});
    }

    private static Result byName(String gamepadName, int[] ids) {
        if (gamepadName != null) {
            String n = gamepadName.toLowerCase(Locale.ROOT);
            if (n.contains("dualsense") || n.contains("ps5")) return new Result(PadProfile.PLAYSTATION, null, Basis.NAME, 0, 0);
            if (n.contains("xbox") || n.contains("xinput")) return new Result(PadProfile.XBOX, null, Basis.NAME, 0, 0);
            if (n.contains("switch") || n.contains("nintendo") || n.contains("joy-con")) return new Result(PadProfile.SWITCH2, null, Basis.NAME, 0, 0);
        }
        return new Result(PadProfile.GENERIC, null, Basis.NONE, ids == null ? 0 : ids[0], ids == null ? 0 : ids[1]);
    }

    /**
     * The USB vendor and product id inside an SDL-style GUID, or null when the GUID carries none. Layout (little endian):
     * bus (2 bytes), name CRC (2), vendor (2), zero (2), product (2), zero (2), version (2), driver (2). A GUID whose vendor / zero /
     * product / zero pattern does not hold is a name-based one.
     */
    static int[] usbIds(String guid) {
        if (guid == null || guid.length() != 32) return null;
        for (int i = 0; i < 32; i++) if (Character.digit(guid.charAt(i), 16) < 0) return null;
        if (!guid.startsWith("0000", 12) || !guid.startsWith("0000", 20)) return null;
        int vendor = le16(guid, 8), product = le16(guid, 16);
        return vendor == 0 ? null : new int[]{vendor, product};
    }

    private static int le16(String hex, int at) {
        return Integer.parseInt(hex.substring(at, at + 2), 16) | (Integer.parseInt(hex.substring(at + 2, at + 4), 16) << 8);
    }
}
