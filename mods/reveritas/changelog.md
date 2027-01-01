# Reveritas 27.01.1
Major optimizations for OpenGL and Vulkan

# New optimizations
- Closed chests, shulkers, signs, beds and item frames are all now drawn like terrain
- Opened chests, banners and the little floaty book on the enchantment table are now drawn together in groups
- Mobs are now animated on the GPU on OpenGL (25-40% faster when tested with 240 mobs)
- Sign text and other texts are now faster than their OpenGL equivalent, fixing a regression
- Rain and snow is much faster 
- Memory use should be lower

## Vulkan 
- Vulkan now runs SDL 3, with native Wayland along-side it
- Game limited to 60 fps when minimized 
SDL 3 is disable-able through configuration

## Visuals
- Chests, signs and item frames should now show after 64 blocks out