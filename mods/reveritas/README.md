<img src="forge122/src/main/resources/icon.png" width="128">

# Reveritas

Reveritas is a free and partially open-source performance & shaders mod for Minecraft clients. It is a fork of Celeritas, which is a fork of Embeddium (which itself
was based on the last FOSS-licensed version of Sodium) and Oculus/Iris.

This is a Forge 1.12.2 focused fork of Celeritas designed for usage in Reverie's 1.12.2 modpacks only. It does not target any other versions and comes bundled with many micro-optimizations. It might have severe mod-compatibility issues due to the difference of rendering architecture on 1.12.2, especially given how many mods make raw OpenGL calls.

## How to use

Just drop it into your mods folder, like any other mod.

## Features
* All features from Sodium 0.5.11, and Celeritas up to commit `f3d5316ce`
* An experimental Vulkan renderer, forked from Polydium for 1.8.9
* Faster world generation through optimized calls and loading

## License

Reveritas is licensed under the Lesser GNU General Public License version 3, with some snippets Polyform Shield v1.0.0. It uses code from Sodium 0.5.11-, Iris, and some components are ported from Polyfrost's Polydium Legacy - under Polyform Shield v1.0.0

Portions of the option screen code are based on Reese's Sodium Options by FlashyReese, and are used under the terms of
the [MIT license](https://opensource.org/license/mit), located in `src/main/resources/licenses/rso.txt`.

Portions of leaf-culling code are based on Sodium Leaf Culling by Olive, and are used under the terms of the MIT license, located in `src/main/resources/licenses/sodium-leaf-culling.txt`

Several patches from Sarcio by QuickSilverMC & rdh are ported to 1.12.2, and are used under the terms of the LGPL-3.0 license.

## Credits

* Polyfrost, for maintaining and working on Polydium for 1.8.9, which this project ported the Vulkan renderer from
* The CaffeineMC team, for developing Sodium 0.5.11 & older, and making it open source
* Asek3, for developing Rubidium, the original port of Sodium 0.5 to Forge
* CelestialAbyss, for developing the Embeddium logo (which is reused here aside from recoloring), and input-Here for some very good visual touchups
* Ven ([@basdxz](https://github.com/basdxz)), for help with translucency sorting, suggesting the general approach for async occlusion culling, and other suggestions during development
* rdh, for leading several key improvements, including faster & better occlusion culling, better AO rendering, etc
* douira, for researching and writing the [paper](https://douira.dev/assets/document/douira-master-thesis.pdf) on which the translucency sorting v3 implementation is based
* grondag, for developing [bitraster](https://github.com/vram-guild/bitraster), the library we vendor for rasterized occlusion culling
* djefrey, for developing [Colorwheel](https://github.com/djefrey/Colorwheel), which our Flywheel backend for shader packs is ported from
* XFactHD, Pepper, and anyone else I've forgotten to mention, for providing valuable code insights
