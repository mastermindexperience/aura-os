#!/system/bin/sh
ui_print "*****************************************"
ui_print "  AuraOS iOS Tweaks for Project Infinity X"
ui_print "  Zero-Drain • No background loops"
ui_print "*****************************************"
ui_print "- Installing system.prop optimizations..."
set_perm_recursive "$MODPATH" 0 0 0755 0644
ui_print "- Done! Reboot to apply."
