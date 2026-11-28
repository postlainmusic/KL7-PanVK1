/*
 * App-private compatibility shim for PanVK's optional legacy gralloc path.
 *
 * This is not a copy or replacement of Android's platform libhardware.
 * The app namespace cannot access VNDK-SP libhardware.so. PanVK's Android
 * HardwareBuffer path does not need hw_get_module(); if a legacy HAL lookup
 * is attempted, fail closed and let the caller use its fallback path.
 */
#include <errno.h>

struct hw_module_t;

int hw_get_module(const char *id, const struct hw_module_t **module)
{
    (void)id;
    if (module)
        *module = 0;
    return -ENODEV;
}
