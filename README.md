<p align="center"><img src=".github/resources/reconify-banner.png" width="100%" alt="Reconify — RedMagic customization"></p>

# Reconify

Reconify 1.0.0 is based on the Iconify 8.0.0 release and is the RedMagic-focused development branch of [Iconify](https://github.com/Mahmud0808/Iconify), an open-source Android customization project by DrDisagree and its contributors. It brings Iconify’s interface, runtime resource overlays and Xposed customization together with device-specific work for RedMagic phones.

## Built on Iconify, shaped by NUBIA-LY

Iconify supplies the foundation: the app, customization framework, overlay tools, Xposed architecture and years of work by its authors, contributors and translators. Reconify is a community fork, not an official REDMAGIC or upstream Iconify product.

[NUBIA-LY](https://github.com/austineyoung2000/nubia-ly) is a major influence on Reconify’s RedMagic support. Its device-specific research and experimentation informed how this branch handles RedMagic SystemUI, including Quick Settings, brightness, notification and volume styling, lock-screen layout and cooling indicators. Those ideas and adaptations are being integrated into Iconify’s existing interface and customization system. NUBIA-LY and Reconify’s RedMagic work are developed by Austin Young (EliteDarkKaiser).

## Branches and compatibility

- **Redmagic** is the Reconify development branch, focused on RedMagic devices. Development has targeted the RedMagic 11 Pro (NX809J), REDMAGIC OS 11 and Android 16; behavior on other devices and firmware can differ.
- **v8.0.0-stable** and **stable** preserve the original Iconify project and branding.
- Root and an appropriate Xposed framework are required for features that depend on them. SystemUI changes can vary by firmware and may require a restart.

Reconify 1.0.0 uses its own application and module identifiers. Android treats it as a new app, so settings and module activation do not automatically transfer from an installed Iconify build. Configure Reconify and its LSPosed scope after installation; avoid running both modules against SystemUI at the same time.

## Screenshots

<p align="center"><img src=".github/resources/reconify-screenshots.png" width="100%" alt="Reconify screenshot presentation for RedMagic 11 Pro"></p>

*Presentation based on screenshots supplied from a RedMagic 11 Pro; the Reconify name has been edited into the preview.*

## Support Reconify

[Donate via PayPal](https://www.paypal.com/donate/?business=3FEXCST893SSQ&no_recurring=0&item_name=Contributions+to+support+my+ROMs+and+software+development+efforts+are+appreciated.&currency_code=USD)

## Builds and support

Development builds are available from [GitHub Actions](https://github.com/austineyoung2000/Iconify/actions). Report Reconify-specific problems in this fork and include diagnostics and your device and firmware version. Upstream Iconify remains available from its [original repository](https://github.com/Mahmud0808/Iconify).

# ❤ Credits

### Thanks to:

- [Android Open Source Project (AOSP)](https://source.android.com) for Android source code.
- [Substratum](https://github.com/substratum/substratum) for overlay building tricks.
- [icons8.com](https://icons8.com) for giving me permission to use their icons.
- [iconsax.io](http://iconsax.io) for in-app icon set.
- [@Jai](https://t.me/jai_08) for helping me with shell script.
- [@Flodor](https://t.me/Rodolphe06), [@modestCat](https://t.me/ModestCat03), [@Jorge ARZ](https://t.me/ArzjoDev), [@ɦʏքɛʀ.sɦ](https://t.me/hyp3r_sh) for helping with resources.
- [AOSPMods](https://github.com/siavash79/AOSPMods), [@siavash79](https://t.me/siavash7999) for helping me with Xposed mods.
- [@Sanely_insane](https://t.me/sanely_insane), [@Jaguar](https://t.me/Jaguar0066) for support and motivation.
- [HideNavBar](https://github.com/Magisk-Modules-Repo/HideNavBar) for the navbar tweaks.
- And everyone who [contributed](https://github.com/Mahmud0808/Iconify/blob/beta/docs/contributors.md) and [translated](https://github.com/Mahmud0808/Iconify/blob/beta/docs/translators.md)... :)

## License

Reconify retains the original project’s [license](LICENSE) and upstream attribution.
