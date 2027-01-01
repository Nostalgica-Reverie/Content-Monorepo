# Re-Console Evergreen 27.01.0
First major release of Re-Console Evergreen for 2027! This update is apart of Drop Day Jan '27.

## Added Essential
Essential has the same compatibility layer as seen in Re-Console Main, through our custom mod Patcher.

## Added Pulsar
Some benchmarks show this mod improving lighting performance by about ~90x.

## Added Chat Heads Legacy
Parity with Re-Console Main. This is one of the few mods still in the pack since its initial release!

## Backported most of the Mash-up packs
Most mash-up packs from BrandonItaly have been backported to 1.12.2. This fills a major content gap!

## Added Reveritas
Reveritas is our *private* fork of Celeritas for 1.12.2, incorporating optimizations from many other mods. Our new performance work should result in major performance gains, and some significant new features.

Some notable new features include;

## Vulkan Rendering on 1.12.2
We ported Polyfrosts Polydium for 1.8.9, adding in Vulkan support in Re-Console Evergreen, Simply Legacy Evergreen and Simply Optimized Forked for 1.12.2. Due to how it wraps OpenGL rather than completely replacing it, it should still largely be compatible with many mods. This is experimental and off by default.

This also includes native Wayland support on linux

Special thanks to Wyvest for giving permission for this!

## Leaf Culling
We ported the former mod that Re-Console used for Leaf Culling, Sodium Leaf Culling to 1.12.2. This results in better performance and a more accurate look to LCE!!

## Optimized Block Entities
Block entities will now also run a lot better for those with a ton of chests and stuff like that.

Overall performance with Reveritas should vary from 2-4x faster than the old Celeritas build we used inside of Evergreen, depending on the situation