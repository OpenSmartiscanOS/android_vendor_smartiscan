# Smartiscan product configuration. Inherited by every Smartiscan device
# (device/xiaomi/houji/device.mk, the emulator lineage_sdk_phone_x86_64, ...).
# Must stay device-independent.

PRODUCT_PACKAGES +=

# userdebug / eng only
PRODUCT_PACKAGES_DEBUG += \
    SmartiscanHello
