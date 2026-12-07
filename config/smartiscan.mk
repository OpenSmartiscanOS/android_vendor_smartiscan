# Smartiscan product configuration. Inherited by every Smartiscan device
# (device/xiaomi/houji/device.mk, the emulator lineage_sdk_phone_x86_64, ...).
# Must stay device-independent.

# Optional, gitignored local settings (e.g. SMARTISCAN_THEME_PACKS for debug builds).
-include vendor/smartiscan/config/local.mk

PRODUCT_PACKAGES += smartiscand

# SDK (P0.3): the shared library and the package that declares org.smartiscan.permission.*
PRODUCT_PACKAGES += org.smartiscan.sdk SmartiscanPlatform

# Theme engine (P0.4): worker started by smartiscand, placeholder default theme in system_ext/etc
PRODUCT_PACKAGES += smartiscan_theme_worker smartiscan_default_theme

# Design system (P0.5): resource package loaded into every process by the frameworks/base hook
# (HOOKS.md), and the shared library with the controls
PRODUCT_PACKAGES += framework-smartiscan-res org.smartiscan.ui

# system_server shell (P0.2): the jar is on SYSTEMSERVERCLASSPATH, SystemServer starts the class listed in
# config_deviceSpecificSystemServices (static framework-res overlay below). No frameworks/base change.
PRODUCT_PACKAGES += smartiscan-service
PRODUCT_SYSTEM_SERVER_JARS_EXTRA += system_ext:smartiscan-service
# Static overlay, merged into framework-res.apk at build time. PRODUCT_ENFORCE_RRO_TARGETS is "*" in this
# build, which would turn the directory into a runtime resource overlay (RRO), so exclude it (same
# mechanism as vendor/lineage/overlay/no-rro). AGENTS.md: no RRO.
PRODUCT_PACKAGE_OVERLAYS += vendor/smartiscan/overlay
PRODUCT_ENFORCE_RRO_EXCLUDED_OVERLAYS += vendor/smartiscan/overlay

# smartiscand policy: system_ext private sepolicy shipped with frameworks/smartiscan (P0.1).
SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS += frameworks/smartiscan/sepolicy/private

# Gesture navigation is the default, using the navbar-mode overlay that ships with A16.
# The overlay must be in the image: a config.xml naming a missing overlay aborts zygote.
PRODUCT_PACKAGES += NavigationBarModeGesturalOverlay
PRODUCT_COPY_FILES += \
    vendor/smartiscan/overlay-config/product-config.xml:$(TARGET_COPY_OUT_PRODUCT)/overlay/config/config.xml

# userdebug / eng only
PRODUCT_PACKAGES_DEBUG += \
    SmartiscanHello \
    SmartiscanCalibration \
    SmartiscanThemePreloader \
    SmartiscanSdkSample \
    SmartiscanSdkSampleNoPerm \
    SmartiscanThemeTest \
    SmartiscanUiShowcase

# Debug theme packs (THEME-SPEC 4.5): theme apks installed to /data on first boot by
# SmartiscanThemePreloader. Soong only copies files inside the source tree, so packs live in the
# gitignored vendor/smartiscan/theme-packs/ (copies, never committed). Default: every apk there.
# PRODUCT_COPY_FILES refuses *.apk, hence the .smtapk name on the device.
SMARTISCAN_THEME_PACKS ?= $(wildcard vendor/smartiscan/theme-packs/*.apk)
ifneq ($(TARGET_BUILD_VARIANT),user)
ifneq ($(strip $(SMARTISCAN_THEME_PACKS)),)
_smt_missing := $(filter-out $(wildcard $(SMARTISCAN_THEME_PACKS)),$(SMARTISCAN_THEME_PACKS))
ifneq ($(_smt_missing),)
$(warning SMARTISCAN_THEME_PACKS: skipping missing $(_smt_missing))
endif
PRODUCT_COPY_FILES += $(foreach f,$(wildcard $(SMARTISCAN_THEME_PACKS)),\
    $(f):$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/smartiscan/theme-packs/$(basename $(notdir $(f))).smtapk)
_smt_missing :=
endif
ifneq ($(strip $(SMARTISCAN_DEFAULT_THEME)),)
PRODUCT_SYSTEM_EXT_PROPERTIES += ro.smartiscan.default_theme=$(SMARTISCAN_DEFAULT_THEME)
endif
endif
