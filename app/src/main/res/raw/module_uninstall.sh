#!/system/bin/sh

# Uninstall Reconify components
pm list packages -3 | cut -d':' -f2 | grep "^ReconifyComponent" | while read -r pkg; do
    pm uninstall "$pkg"
done
