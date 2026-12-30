package com.cyoriasmp.core.module;

/**
 * A lifecycle unit hosted by the single CyoriaCore Bukkit plugin.
 *
 * Modules deliberately do not extend JavaPlugin. Bukkit only owns one plugin
 * lifecycle for the merged artifact; modules receive that lifecycle through
 * this interface instead.
 */
public interface CyoriaModule {
    /** Called once after the module class is instantiated and before enable(). */
    default void load(ModuleContext context) throws Exception {
    }

    void enable() throws Exception;

    /** Optional in-place reload hook. Runtime may choose full unload/reload instead. */
    default void reload() throws Exception {
        throw new UnsupportedOperationException("Module does not support in-place reload");
    }

    void disable();
}
