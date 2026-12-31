# LET!EM!BURN! 1.3.0

For Minecraft 1.21.1, NeoForge 21.1.248 or later, Create 6.0.10 and Sable 2.0.3 or later in the 2.x series. No new mods are required.

## Added

* **Mekanism** fission reactors on moving structures now release radiation where the leak occurs. Overflow and meltdowns leave the radiation source at that spot as the structure moves away. Mekanism still controls the dose, accumulation and decay. [Issue #1](https://github.com/DragonsPlusMinecraft/LETEMBURN/issues/1)

## Fixed

* **Nuclear Science** 0.9.x and 0.10.x no longer crash during mod loading. Reactor radiation, sounds, heat damage, meltdowns and escaping plasma use the correct world positions on moving structures.
* **Ballistix** endothermic, exothermic and hypersonic blasts now use their own configured radii for physical impulses on 1.0.14 and later. Earlier versions keep the shared sonic radius.
