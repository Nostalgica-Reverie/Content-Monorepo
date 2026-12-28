# Builds every Rekindled Legacy pack; see README.md
import zipfile
import math
import json,os,shutil,glob,copy,sys
import sources,textures
HERE=os.path.dirname(os.path.abspath(__file__))+'/'; os.chdir(HERE+'../..'); R=os.getcwd()+'/modpacks/'; I=HERE+'input/'
H=I+'old/'; V=sources.unpack('minecraft','data/minecraft/')+'data/minecraft/'; MB=sources.unpack('moderner-beta','data/moderner_beta/','resourcepacks/reduced_height/')
CORE=R+'.bases/rekindled-common/1.21.1-neoforge/'; TU=lambda n:f'{R}rekindled/1.21.1-neoforge-tu{n}/'
TUS=[1,3,5,7,9]; DP='global_packs/required_data/'; RP='global_packs/required_resources/'
rd=lambda p:json.load(open(p))
def wr(p,d,compact=False):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w').write((d if isinstance(d,str) else json.dumps(d,indent=2,ensure_ascii=False))+('' if isinstance(d,str) else '\n'))
def cp(a,b): os.makedirs(os.path.dirname(b),exist_ok=True); shutil.copyfile(a,b)
def tree(a,b,skip=lambda r:False):
    for f in glob.glob(glob.escape(a)+'/**/*',recursive=True):
        r=os.path.relpath(f,a)
        if os.path.isfile(f) and not skip(r): cp(f,os.path.join(b,r))
def meta(p,desc,fmt): wr(p,{"pack":{"pack_format":fmt,"description":desc}})

# ---- content: the item table, by the title update that added it
A1=I+'old/TU1 Assets/'; LG='assets/legacy/'
tu1=[i[10:] for i in open(I+'tu1.items').read().split() if not i.endswith('_spawn_egg') and 'chainmail' not in i and i!='minecraft:wet_sponge']
tu1=['petrified_oak_slab' if i=='oak_slab' else i for i in tu1]
EGGS='blaze cave_spider chicken ghast magma_cube mooshroom pig sheep silverfish skeleton slime spider squid villager wolf zombified_piglin zombie cow creeper enderman'.split()
ADDED={1:sorted(tu1),
3:'piston sticky_piston shears'.split(),
5:'chainmail_helmet chainmail_chestplate chainmail_leggings chainmail_boots stone_bricks mossy_stone_bricks cracked_stone_bricks infested_stone infested_cobblestone infested_stone_bricks brick_slab stone_brick_slab brick_stairs stone_brick_stairs brown_mushroom_block red_mushroom_block mushroom_stem melon vine iron_bars glass_pane oak_fence_gate chicken cooked_chicken beef cooked_beef ender_pearl melon_seeds melon_slice pumpkin_seeds rotten_flesh cobweb music_disc_11 music_disc_blocks music_disc_chirp music_disc_far music_disc_mall music_disc_mellohi music_disc_stal music_disc_strad music_disc_wait music_disc_ward'.split(),
7:'end_portal_frame end_stone nether_bricks nether_brick_fence nether_brick_stairs brewing_stand enchanting_table cauldron lily_pad mycelium blaze_rod ghast_tear gold_nugget glass_bottle potion splash_potion spider_eye fermented_spider_eye ender_eye glistering_melon_slice nether_wart blaze_powder magma_cream experience_bottle'.split(),
9:'spruce_planks birch_planks oak_slab spruce_slab birch_slab spruce_stairs birch_stairs sandstone_stairs nether_brick_slab oak_button dragon_egg fire_charge nether_brick item_frame'.split()+[e+'_spawn_egg' for e in EGGS]}
MOBS={1:'chicken cow creeper ghast pig sheep skeleton slime spider squid wolf zombie zombified_piglin'.split(),5:'cave_spider enderman silverfish'.split(),7:'blaze magma_cube mooshroom snow_golem villager'.split(),9:['ender_dragon']}
allowed=lambda t:{i for k,v in ADDED.items() if k<=t for i in v}
sh=lambda x:x.split(':')[-1]

# ---- core datapack: Moderner Beta's reduced height, then the TU3-era pack (TU1's without its tick function)
C=CORE+DP+'Rekindled Legacy Datapack/'; shutil.rmtree(CORE+'global_packs',ignore_errors=True); os.makedirs(CORE+DP,exist_ok=True); shutil.copy(I+'classic-villages.bun.json',CORE+DP)
tree(MB+'resourcepacks/reduced_height/data',C+'data')
ERA=['worldgen/world_preset/','dimension/','dimension_type/','configured_carver/beta_canyon','noise_settings/beta.json','has_structure/village_plains','has_structure/mineshaft.json','has_structure/stronghold','has_structure/nether_fortress','tags/item/oak_logs','tags/block/oak_logs','tags/item/planks','tags/block/planks','tags/function','/function/','loot_table/chests/','recipe/golden_apple','biome/nether_wastes','recipe/enchanted_golden_apple','recipe/wooden_sign','loot_table/blocks/oak_leaves']
h=H+'tu3-mr/'+DP+'Rekindled Legacy Datapack/'
tree(h+'data',C+'data',lambda r:any(e in 'data/'+r for e in ERA) or r.endswith('normal.json') and 'world_preset' in r)
cp(h+'pack.png',C+'pack.png'); m=rd(h+'pack.mcmeta'); m['pack']={"pack_format":48,"description":"What every Rekindled Legacy title update shares"}; wr(C+'pack.mcmeta',m)
for x in 'wooden_door wooden_fence pink_dye_from_red_white_dye light_blue_dye light_gray_dye magenta_dye'.split(): os.unlink(C+f'data/minecraft/recipe/{x}.json') # second copies of a listed recipe
for f in glob.glob(C+'data/minecraft/recipe/*.json'):
    r=rd(f)
    if isinstance(r.get('result'),str): r['result']={"id":r['result']}; wr(f,r); print('fixed result',os.path.basename(f))
import re
bp=C+'data/moderner_beta/worldgen/biome/beta_warm_ocean.json'; wr(bp,json.loads(re.sub(r',(\s*[}\]])',r'\1',open(bp).read())))
d=rd(V+'dimension_type/the_nether.json'); d['coordinate_scale']=3.0; wr(C+'data/minecraft/dimension_type/the_nether.json',d)
for f in glob.glob(V+'wolf_variant/*.json'): d=rd(f); d['biomes']=[]; wr(C+'data/minecraft/wolf_variant/'+os.path.basename(f),d)
wr(C+'data/minecraft/tags/worldgen/biome/allows_surface_slime_spawns.json',{"replace":True,"values":[]})
d=rd(C+'data/minecraft/dimension_type/overworld.json'); d['monster_spawn_block_light_limit']=15; d['height']=d['logical_height']=256; wr(C+'data/minecraft/dimension_type/overworld.json',d)
for x in 'overworld large_biomes amplified'.split(): f=C+f'data/minecraft/worldgen/noise_settings/{x}.json'; d=rd(f); d['noise']['height']=256; wr(f,d)
d=rd(V+'worldgen/structure_set/strongholds.json'); d['placement'].update(count=1,distance=4,spread=1); wr(C+'data/minecraft/worldgen/structure_set/strongholds.json',d)
wr(C+'data/minecraft/worldgen/structure_set/nether_complexes.json',{"placement":{"type":"minecraft:concentric_rings","count":1,"distance":1,"preferred_biomes":[],"salt":0,"spread":1},"structures":[{"structure":"minecraft:fortress","weight":1}]})
wr(C+'data/minecraft/worldgen/structure_set/villages.json',{"placement":{"type":"minecraft:random_spread","salt":10387312,"separation":6,"spacing":13},"structures":[{"structure":"minecraft:village_plains","weight":1}]})
wr(C+'data/minecraft/tags/enchantment/in_enchanting_table.json',{"replace":True,"values":['minecraft:'+e for e in 'protection fire_protection feather_falling blast_protection projectile_protection respiration aqua_affinity sharpness smite bane_of_arthropods knockback fire_aspect looting efficiency silk_touch unbreaking fortune power punch flame infinity'.split()]})
# villages: Classic Villages brings the buildings from before 1.14; no zombie villages, wheat only, nobody but villagers
rule=lambda a,b,p=None:{"input_predicate":{"predicate_type":"minecraft:block_match","block":"minecraft:"+a},"location_predicate":{"predicate_type":"minecraft:always_true"},"output_state":{"Name":"minecraft:"+b,**({"Properties":p} if p else {})}}
one=lambda loc,proc:{"elements":[{"element":{"element_type":"minecraft:legacy_single_pool_element","location":"minecraft:village/"+loc,"processors":proc,"projection":"rigid"},"weight":1}],"fallback":"minecraft:empty"}
wr(C+'data/minecraft/worldgen/template_pool/village/plains/spawn_offset.json',one('plains/town_centers/well_offset','minecraft:empty'))
wr(C+'data/minecraft/worldgen/template_pool/village/common/crop_plots.json',one('common/farms/crop_wheat','minecraft:crop_common'))
E0={"elements":[{"element":{"element_type":"minecraft:empty_pool_element"},"weight":1}],"fallback":"minecraft:empty"}
for p in 'animals butcher_animals cats iron_golem sheep'.split(): wr(C+f'data/minecraft/worldgen/template_pool/village/common/{p}.json',E0)

# ---- features from after TU9 that the old datapack left in
for x in 'fossil_upper fossil_lower desert_well blue_ice iceberg_blue iceberg_packed pile_hay'.split(): wr(C+f'data/minecraft/worldgen/placed_feature/{x}.json',{"feature":"minecraft:"+{'fossil_upper':'fossil_coal','fossil_lower':'fossil_diamonds'}.get(x,x),"placement":[{"type":"minecraft:count","count":0}]})

for f in glob.glob(V+'worldgen/configured_feature/*bees*.json'):
    d=rd(f); d['config']['decorators']=[]; wr(C+'data/minecraft/worldgen/configured_feature/'+os.path.basename(f),d)

d=rd(V+'worldgen/placed_feature/end_platform.json'); d['placement'][0]['positions']=[[60,49,60]]; wr(C+'data/minecraft/worldgen/placed_feature/end_platform.json',d)

tree(I+'datapack',C)

# ---- core assets: what TU1 and later share; each TU keeps the rest
T1ONLY=['block/bricks.png','block/cobblestone.png','block/dispenser_front_old.png','block/dispenser_front.png','block/dispenser_front_vertical.png','block/mossy_cobblestone.png','item/cooked_porkchop.png','item/cooked_salmon.png','item/porkchop.png']
own=lambda r:'/tip_overrides/' in r or any(r.endswith('textures/'+t) for t in (*T1ONLY,*textures.NAMES)) or r.endswith(('creative_tab_listing.json','crafting_tab_listing.json','panorama_day.png','panorama_night.png','packopt.json','texts/tips.json','create_world_screen.json','world_templates.json','tutorial.mcsave'))
tree(A1,CORE+RP+'Rekindled Legacy Assets',own)
m={'pack':{'pack_format':34,'description':'What every Rekindled Legacy title update looks like'}}; wr(CORE+RP+'Rekindled Legacy Assets/pack.mcmeta',m)
AS=CORE+RP+'Rekindled Legacy Assets/assets/minecraft/'
import struct,zlib # a clear border texture: the edge can be felt, not seen
_c=lambda k,b_: struct.pack('>I',len(b_))+k+b_+struct.pack('>I',zlib.crc32(k+b_))
os.makedirs(AS+'textures/misc',exist_ok=True); open(AS+'textures/misc/forcefield.png','wb').write(b'\x89PNG\r\n\x1a\n'+_c(b'IHDR',struct.pack('>IIBBBBB',16,16,8,6,0,0,0))+_c(b'IDAT',zlib.compress((b'\0'+b'\0'*64)*16))+_c(b'IEND',b''))
for x in('sounds.json',): t_=open(AS+x).read().replace('"replace": "true"','"replace": true').replace('"stream": "true"','"stream": true'); open(AS+x,'w').write(t_)
SOUNDS={**rd(AS+'sounds.json'),**rd(I+'mobs/assets/core_sounds.json')}
SONGS='minecraft clark sweden subwoofer_lullaby living_mice haggstrom danny key oxygene dry_hands wet_hands mice_on_venus'.split()
SOUNDS['music.game']={"replace":True,"sounds":[{"name":"music/game/"+x,"stream":True} for x in SONGS]}
for x in('music.under_water','music.nether.nether_wastes'): SOUNDS[x]={"replace":True,"sounds":[{"name":"music.game","type":"event"}]}
wr(AS+'sounds.json',SOUNDS)
for x in 'diamond bed intothenether leaderofthepack moartools'.split(): os.unlink(AS+f'models/item/{x}.json')
base_l=sources.unpack('legacy4j','assets/legacy/')+'assets/legacy/'

UI=CORE+RP+'Rekindled Legacy Assets/assets/legacy/ui_definitions/'
d_=rd(UI+'legacy_crafting_screen.json'); d_['elements']['inventoryOffset'].update(type='put_vec3',value=[-42.5,0.0,0.0]); wr(UI+'legacy_crafting_screen.json',d_)
os.unlink(UI+'how_to_play_screen.json') # makes the page list zero pixels wide
wr(UI+'inventory_screen.json',{"targetType":"class","targetUI":"net.minecraft.client.gui.screens.inventory.InventoryScreen","elements":{"offhand":{"type":"put_legacy_slot","range":"[45,45]","isVisible":False}}})
wr(CORE+RP+'Rekindled Legacy Assets/assets/legacy/store_categories.json',[x for x in rd(base_l+'store_categories.json') if x['id']=='skinpacks'])

# ---- the console's first 20 achievements (all it had until TU24)
def got(*i): return {'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':i[0] if len(i)==1 else ['minecraft:'+x for x in i]}]}}
kinds=lambda t,m='wooden stone iron golden diamond':[f'{x}_{t}' for x in m.split()]
IMP={'trigger':'minecraft:impossible'}
rider=lambda **v:[{'condition':'minecraft:entity_properties','entity':'this','predicate':{'vehicle':v}}]
ACH=[('takinginventory',None,'Taking Inventory','Open your inventory.','book',IMP),
('gettingwood','takinginventory','Getting Wood','Punch a tree until a block of wood pops out.','oak_log',got('#minecraft:logs')),
('benchmarking','gettingwood','Benchmaking','Craft a workbench with four blocks of wooden planks.','crafting_table',got('minecraft:crafting_table')),
('timetomine','benchmarking','Time to Mine!','Use planks and sticks to make a pickaxe.','wooden_pickaxe',got(*kinds('pickaxe'))),
('hottopic','timetomine','Hot Topic','Construct a furnace out of eight cobblestone blocks.','furnace',got('minecraft:furnace')),
('acquirehardware','hottopic','Acquire Hardware','Smelt an iron ingot.','iron_ingot',got('minecraft:iron_ingot')),
('timetofarm','benchmarking','Time to Farm!','Make a hoe.','stone_hoe',got(*kinds('hoe'))),
('bakebread','timetofarm','Bake Bread','Turn wheat into bread.','bread',got('minecraft:bread')),
('thelie','timetofarm','The Lie','Bake a cake using: wheat, sugar, milk and eggs.','cake',got('minecraft:cake')),
('gettinganupgrade','timetomine','Getting an Upgrade','Construct a better pickaxe.','stone_pickaxe',got(*kinds('pickaxe','stone iron golden diamond'))),
('deliciousfish','hottopic','Delicious Fish','Catch and cook fish!','cooked_cod',got('minecraft:cooked_cod')),
('onarail','acquirehardware','On A Rail','Travel by minecart to a point at least 500m in a single direction from where you started.','rail',IMP),
('timetostrike','benchmarking','Time to Strike!','Use planks and sticks to make a sword.','wooden_sword',got(*kinds('sword'))),
('monsterhunter','timetostrike','Monster Hunter','Attack and destroy a monster.','iron_sword',{'trigger':'minecraft:player_killed_entity','conditions':{'entity':[{'condition':'minecraft:entity_properties','entity':'this','predicate':{'type':['minecraft:'+x for x in 'zombie skeleton spider creeper slime ghast zombified_piglin cave_spider silverfish enderman blaze magma_cube ender_dragon giant'.split()]}}]}}),
('cowtipper','timetostrike','Cow Tipper','Harvest some leather.','leather',got('minecraft:leather')),
('whenpigsfly','cowtipper','When Pigs Fly','Use a saddle to ride a pig, and then have the pig get hurt from fall damage while riding it.','saddle',{'trigger':'minecraft:tick','conditions':{'player':rider(type='minecraft:pig',movement={'fall_distance':{'min':5}})}}),
('leaderofthepack','timetostrike','Leader Of The Pack','Befriend five wolves.','bone',IMP),
('moartools','timetomine','MOAR Tools','Construct one type of each tool.','iron_shovel',None),
('dispensewiththis','acquirehardware','Dispense With This','Construct a dispenser.','dispenser',got('minecraft:dispenser')),
('intothenether','acquirehardware','Into The Nether','Construct a Nether Portal.','obsidian',{'trigger':'minecraft:changed_dimension','conditions':{'to':'minecraft:the_nether'}})]
this=lambda p:{'condition':'minecraft:entity_properties','entity':'this','predicate':p}
NOT_CREATIVE=[this({'type_specific':{'type':'minecraft:player','gamemode':['survival','adventure']}}),{'condition':'minecraft:inverted','term':this({'nbt':'{Tags:["rekindled.creative"]}'})}]
assert len(ACH)==20
for id_,par,ti,de,ic,cr in ACH:
    a={'display':{'icon':{'id':'minecraft:'+ic},'title':ti,'description':de,'announce_to_chat':False},'criteria':{'requirement':cr} if cr else {t:got(*kinds(t)) for t in('pickaxe','shovel','axe','hoe')}}
    for c_ in a['criteria'].values():
        if c_ is IMP: continue
        c_['conditions']={**c_['conditions'],'player':c_['conditions'].get('player',[])+NOT_CREATIVE}
    if par: a['parent']='minecraft:minecraft/'+par
    else: a['display']['background']='minecraft:textures/block/dirt.png'
    wr(C+f'data/minecraft/advancement/minecraft/{id_}.json',a)
d_=rd(C+'pack.mcmeta'); d_['filter']['block']+=[{'namespace':'minecraft','path':'advancement/minecraft/.*'},{'namespace':'minecraft','path':'dimension/the_nether.json'}]; wr(C+'pack.mcmeta',d_)
m['pack']={'pack_format':34,'description':m['pack']['description']}; wr(CORE+RP+'Rekindled Legacy Assets/pack.mcmeta',{**m,'filter':{'block':[{'namespace':'legacy','path':'font/hires.json'}]}})
wr(CORE+RP+'Rekindled Legacy Assets/assets/legacy/font/hires.json',{"providers":[{"type":"reference","id":"minecraft:include/space"},{"type":"reference","id":"minecraft:include/default"},{"type":"reference","id":"minecraft:include/unifont"}]})
def crafting(t):
    ok=allowed(t); rec={}
    for f in glob.glob(V+'recipe/*.json')+glob.glob(C+'data/minecraft/recipe/*.json'):
        d=rd(f); r=d.get('result'); r=r if isinstance(r,str) else (r or {}).get('id','')
        rec[os.path.basename(f)[:-5]]=sh(r)
    GONE={'mossy_stone_bricks_from_vine','mossy_stone_bricks_from_moss_block','mossy_cobblestone_from_vine','mossy_cobblestone_from_moss_block','stick_from_bamboo_item','cracked_stone_bricks'}|({'pumpkin_seeds'} if t<6 else set())
    out=[]
    for tab in rd(base_l+'crafting_tab_listing.json'):
        L=[]
        for g in tab['listing']:
            if isinstance(g,str): g={'recipes':[g]}
            rs=[r for r in g.get('recipes',[]) if isinstance(r,str) and rec.get(sh(r)) in ok and sh(r) not in GONE and rec.get(sh(r)) not in('chiseled_sandstone','cut_sandstone')]
            if rs: L.append({**g,'recipes':rs})
        if L: out.append({**tab,'listing':L})
    return out
POT='water mundane thick awkward fire_resistance long_fire_resistance harming strong_harming healing strong_healing poison long_poison strong_poison regeneration long_regeneration strong_regeneration slowness long_slowness strength long_strength strong_strength swiftness long_swiftness strong_swiftness weakness long_weakness'.split()
def creative(t):
    ok=allowed(t); out=[]
    for tab in rd(base_l+'creative_tab_listing.json'):
        L=[]
        for i in tab['listing']:
            if isinstance(i,str):
                if sh(i) in ok and sh(i) not in('potion','splash_potion'): L.append(i)
            elif sh(i.get('item',i.get('id','')) ) in ok:
                p=i.get('components',{}).get('minecraft:potion_contents')
                p=sh(p if isinstance(p,str) else (p or {}).get('potion','x'))
                if p in POT and not(p=='awkward' and t<8): L.append(i)
        if L: out.append({**tab,'listing':L})
    return out

# ---- loot: chests, cut down to what the title update has
def loot(t,name):
    f=h+'data/minecraft/loot_table/chests/'+name+'.json'; d=rd(f) if os.path.exists(f) else {}
    if not d.get('pools') : d=rd(V+'loot_table/chests/'+name+'.json')
    if name=='nether_bridge': d=rd(V+'loot_table/chests/nether_bridge.json')
    ok=allowed(t); NOF={'minecraft:enchant_with_levels','minecraft:enchant_randomly'}
    for p in d['pools']:
        E=[]
        for e in p['entries']:
            if e.get('type')=='minecraft:item':
                if sh(e['name'])=='salmon': e['name']='minecraft:cod'
                if sh(e['name']) not in ok: continue
                if any(x['function'] in NOF for x in e.get('functions',[])): continue
            elif e.get('type') not in('minecraft:empty',): 
                if e.get('type')!='minecraft:tag': continue
            E.append(e)
        p['entries']=E
    d['pools']=[p for p in d['pools'] if any(e.get('type')!='minecraft:empty' for e in p['entries'])]
    return d

# ---- world presets
SEA=(1,4)
def preset(t):
    src={1:'beta_xbox_legacy',3:'beta_xbox_legacy',5:'beta_1_8_1',7:'release_1_0_0',9:'release_1_1'}[t]
    d=rd(MB+f'data/moderner_beta/moderner_beta/settings_preset/{src}.json'); c=d['chunkSettings']
    c['moderner_beta:deepslate_generation']['enabled']=False
    c['moderner_beta:world_border']={"centerType":"origin","enabled":True,"falloffType":"smooth_ocean","groundLevel":54,"width":864}
    if t>=5:
        # stock land odds leave some 864-block maps nearly all ocean: start as land and add seas
        pl=d['biomeSettings']['moderner_beta:fractal_layers']['pipeline']; pl[0]['landChance']=1
        # rivers sit at a larger scale than the shrunken biomes, so they can't share the land's coastline
        for l in pl:
            if l['type']=='moderner_beta:init_river': l['parent']='dry'
            if l['type']=='moderner_beta:weighted_pool' and l['id']=='snow': l['targets'][1]['weight']=6
            for c_ in l.get('predicate',{}).get('terms',[]):
                if c_.get('denominator')==100: c_['denominator']=2
        pl.insert(1,{"type":"moderner_beta:init_land","id":"dry","landChance":1,"seed":1})
        zooms=[i for i,l in enumerate(pl) if l['type'] in('moderner_beta:fuzzy_zoom','moderner_beta:modal_zoom') and l['id'].startswith('land')]
        pl[zooms[-6]:zooms[-6]]=[
            {"type":"moderner_beta:weighted_pool","id":"sea","seed":7,"targets":[{"data":{"type":"biome","value":"minecraft:ocean"},"weight":SEA[0]},{"data":{"type":"biome","value":"minecraft:the_void*null"},"weight":SEA[1]}]},
            {"type":"moderner_beta:biome_replacement","parent":"land","id":"land","seed":0,"targets":{"minecraft:plains":{"type":"layer","value":"sea"}}}]
    d['name']={"text":f"Rekindled Legacy TU{t}"}; d['description']={"text":"864 blocks wide, like the console's worlds"}
    return d
E5=['moderner_beta:late_beta_plains','minecraft:desert']; FOREST={5:['minecraft:forest'],7:['minecraft:forest'],9:['minecraft:forest']}
LAND={5:['minecraft:desert','minecraft:forest','minecraft:river','moderner_beta:late_beta_extreme_hills','moderner_beta:late_beta_swampland','moderner_beta:late_beta_plains','moderner_beta:late_beta_taiga'],
7:['minecraft:desert','minecraft:forest','minecraft:river','moderner_beta:late_beta_extreme_hills','moderner_beta:early_release_swampland','moderner_beta:late_beta_plains','moderner_beta:late_beta_taiga','moderner_beta:early_release_ice_plains'],
9:['minecraft:desert','minecraft:forest','minecraft:river','minecraft:beach','moderner_beta:early_release_extreme_hills','moderner_beta:early_release_swampland','moderner_beta:late_beta_plains','moderner_beta:early_release_taiga','moderner_beta:early_release_ice_plains']}
OCEAN=['minecraft:ocean','minecraft:frozen_ocean','minecraft:deep_ocean']
tag=lambda v:{"replace":True,"values":v}

NT0=rd(H+'tu3-mr/config/nostalgic_tweaks/nostalgic_tweaks.json'); NT1=rd(H+'tu1-mr/config/nostalgic_tweaks/nostalgic_tweaks.json')
JAR=zipfile.ZipFile(glob.glob('modpacks/.bases/rekindled-common/1.21.1-neoforge/mods/moderner-beta*.jar')[0]); JN=set(JAR.namelist())
def biome(i,D):
    ns,p=i.split(':'); rel=f'{ns}/worldgen/biome/{p}.json'
    for q in(D+rel,C+'data/'+rel):
        if os.path.exists(q): return rd(q)
    return json.loads(JAR.read('data/'+rel)) if 'data/'+rel in JN else rd(V+f'worldgen/biome/{p}.json')
def merged(rel,D):
    for q in(D+rel,C+'data/'+rel):
        if os.path.exists(q): return rd(q)
    if 'data/'+rel in JN: return json.loads(JAR.read('data/'+rel))
    q=V+rel[len('minecraft/'):]
    return rd(q) if rel.startswith('minecraft/') and os.path.exists(q) else None
biome_ids=lambda t:['moderner_beta:'+os.path.basename(n)[:-5] for n in JN if n.startswith('data/moderner_beta/worldgen/biome/beta_') and n.endswith('.json')] if t<5 else sorted({*LAND[t],*OCEAN,'minecraft:frozen_river','minecraft:beach','minecraft:mushroom_fields'})
import worldgen
def spawns(t,D): # the spawn lists of Beta 1.7.3, Beta 1.8.1 and 1.0.1
    S_=lambda n,w,a=4,b=4:{"type":"minecraft:"+n,"weight":w,"minCount":a,"maxCount":b}
    farm=[S_('sheep',12),S_('pig',10),S_('chicken',10),S_('cow',8)]; wolf=[S_('wolf',2 if t<5 else 5)]
    dark=[S_(n,10) for n in 'spider zombie skeleton creeper slime'.split()]+([S_('enderman',1,1,4)] if t>=5 else [])
    ids=biome_ids(t)
    for i in ids:
        d=biome(i,D); p=i.split(':')[1]; bare=any(x in p for x in('desert','ocean','river','beach','sky')) and p!='beta_ice_desert'
        d['spawners']={"monster":dark,"creature":[] if bare else farm+(wolf if 'forest' in p or 'taiga' in p else []),"water_creature":[S_('squid',10)]}
        if p=='mushroom_fields': d['spawners']={"creature":[S_('mooshroom',8,4,8)] if t>=7 else [],"water_creature":[S_('squid',10)]}
        if t>=7 and p=='late_beta_plains': d['spawners']['creature'].append(S_('mooshroom',1,4,8))
        d['spawn_costs']={}; wr(D+i.replace(':','/worldgen/biome/')+'.json',d)
    for x in('nether_wastes',*(['flat_nether'] if t>=5 else [])):
        q=D+('rekindled' if x=='flat_nether' else 'minecraft')+f'/worldgen/biome/{x}.json'; d=rd(q)
        d['spawners']={"monster":[S_('ghast',50),S_('zombified_piglin',100)]+([S_('magma_cube',1)] if t>=7 else [])}; d['spawn_costs']={}; wr(q,d)
    f=rd(V+'worldgen/structure/fortress.json'); f['spawn_overrides']={"monster":{"bounding_box":"piece","spawns":[S_('blaze',10,2,3),S_('zombified_piglin',10),S_('magma_cube',3)]}}
    if t>=7: wr(D+'minecraft/worldgen/structure/fortress.json',f)

def tweaks(t):
    d=copy.deepcopy(NT1 if t==1 else NT0); g=d['gameplay']; e=d['eyeCandy']; s=d['sound']
    g['punchTntIgnition']=t==1; g['oldSheepPunching']=t<3; g['randomSheepWoolRegen']=t<9; g['disableSheepEatGrass']=t<9
    g['customItemStacking']['items' if 'items' in g['customItemStacking'] else next(k for k,v in g['customItemStacking'].items() if isinstance(v,dict))].pop('minecraft:oak_trapdoor',None)
    e['windowTitleText']=f'Rekindled Legacy TU{t}'; e['hideHungerBar']=t<5; e['hideExperienceBar']=t<7; e['renderVoidFog']=t==5
    if t>=5:
        s['oldHurt']=False; e['oldCloudHeight']=128
    # its swapped songs are hidden from Legacy4J, which then can't fade them out; sounds.json picks the songs instead
    s['musicForMenu']=s['musicForCreative']='MODERN'; s['replaceOverworldBiomeMusic']=s['replaceNetherBiomeMusic']=s['replaceGameplayMusic']=False
    if t>=5:
        for k in 'disableSprint disableHunger instantEat oldFoodStacking preventHungerEffect instantBow disableAnimalPanic disableCriticalHit oldZombiePigmenDrops oldSkeletonDrops oldChickenDrops oldZombieDrops oldCowDrops oldNightmares'.split(): g[k]=False
        for k in('customFoodHealth','customFoodStacking'): g[k]['disabled']=True
        e['oldChest']=False; s['oldChest']=False; s['disableChest']=False
    if t>=7:
        for k in 'disableOrbSpawn disableOrbRendering disableEnchantTable disableAnimalBreeding disableAnimalTempting disableBabyAnimalSpawning oldSpiderDrops oldStyleCaveSpiderDrops oldStyleMooshroomDrops invincibleBow'.split(): g[k]=False
        e['oldNoSelectedItemName']=False
    def over(a,b):
        for k,v in b.items():
            if isinstance(v,dict) and isinstance(a.get(k),dict) and k!='items': over(a[k],v)
            else: a[k]=v
    over(d,NTFIX[f'tu{t}'])
    mob=copy.deepcopy(NTMOB[f'tu{t}'])
    for sec,k in(('eyeCandy','disabledParticles'),('sound','disabledGlobalSounds')):
        old=d[sec].get(k,{}); mob[sec][k]['list']=sorted({*([] if old.get('disabled') else old.get('list',old.get('items',[]))),*mob[sec][k]['list']})
    over(d,mob)
    for x in d.values():
        for k in DEAD: isinstance(x,dict) and x.pop(k,None)
    return d
NTMOB=rd(I+'mobs/nostalgic_tweaks.json'); NTFIX=rd(I+'nostalgic_tweaks_changes.json')
DEAD='disableBrightness sunsetSunriseType xbox360BlueVoidColor disableGolemCreation disableSneakingUnderSlabs disableCrawling disableBonemealShortGrass disableTallGrassBonemeal disableCocoaBeanPlacement disableSoulFire disableWaterBonemeal'.split()

def png(p,w,h):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'wb').write(b'\x89PNG\r\n\x1a\n'+_c(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+_c(b'IDAT',zlib.compress((b'\0'+b'\0'*4*w)*h))+_c(b'IEND',b''))
def enchanting(A): # no lapis: the item sits alone under the book, and rows show runes and a price without orbs
    slot=lambda n,**k:{"type":"put_legacy_slot","range":f"[{n},{n}]",**k}
    for name,cond,x,y,size in(('enchantment_screen','${uiMode.hd}||${uiMode.fhd}',34,66,21),('enchantment_screen_480','${uiMode.sd}',20,49,13)):
        wr(A+f'assets/legacy/ui_definitions/{name}.json',{"targetType":"class","targetUI":"net.minecraft.client.gui.screens.inventory.EnchantmentScreen","applyCondition":cond,
            "elements":{"item":slot(0,x=x,y=y,width=size,height=size),"lapis":slot(1,isVisible=False)}})
    for n in(1,2,3):
        for x in('','_disabled'): png(A+f'assets/minecraft/textures/gui/sprites/container/enchanting_table/level_{n}{x}.png',16,16)
    d=rd(base_l+'ui_definitions/how_to_play/enchantment.json')
    def walk(o):
        if isinstance(o,list): return [walk(x) for x in o]
        if not isinstance(o,dict): return o
        if 'lapis_slot' in o:
            for k,v in o.items():
                if isinstance(v,dict) and v.get('type')=='put_legacy_slot' and k!='lapis_slot': v['x']={'${panel.x}+19':'${panel.x}+34','${panel.x}+10':'${panel.x}+20'}[v['x']]
            o.pop('lapis_slot')
        return {k:walk(v) for k,v in o.items()}
    wr(A+'assets/legacy/ui_definitions/how_to_play/enchantment.json',walk(d))
def brewing(A): # no fuel until TU46
    wr(A+'assets/legacy/ui_definitions/brewing_stand_screen.json',{"targetType":"class","targetUI":"net.minecraft.client.gui.screens.inventory.BrewingStandScreen",
        "elements":{"fuel":{"type":"put_legacy_slot","range":"[4,4]","isVisible":False}}})
    png(A+'assets/legacy/textures/gui/sprites/container/brewing_coil_flame.png',34,22)
    png(A+'assets/minecraft/textures/gui/sprites/container/brewing_stand/fuel_length.png',18,4)
    d=rd(base_l+'ui_definitions/how_to_play/brewing.json')
    for e in d['elements']:
        for k in('blaze_coil','blaze_coil_fuel','blaze_slot'): del e['elements']['brewing_inventory']['elements'][k]
    wr(A+'assets/legacy/ui_definitions/how_to_play/brewing.json',d)

def old_shapes(A,t): # corners and lock bars never show, even for blocks the world was generated with
    S=sources.unpack('minecraft','assets/minecraft/blockstates/')+'assets/minecraft/blockstates/'
    def keep(name,drop,value):
        v={}
        for k,m in rd(S+name)['variants'].items():
            k=dict(x.split('=') for x in k.split(','))
            if k.pop(drop)==value: v[','.join(f'{a}={b}' for a,b in k.items())]=m
        wr(A+'assets/minecraft/blockstates/'+name,{'variants':v})
    keep('repeater.json','locked','false')
    for x in sorted(allowed(t)):
        if x.endswith('_stairs'): keep(x+'.json','shape','straight')

PICTURED=dict(emerald='diamond',acacia_stairs='oak_stairs',birch_door='oak_door',dark_oak_door='oak_door',cobblestone_wall='cobblestone',glass_pane='glass',pumpkin_seeds='wheat_seeds',stone_brick_stairs='cobblestone_stairs')
def tips(t): # the console's own wording; Minecon Paris was in November 2012, between TU5 and TU7
    out=[]
    for x in rd(A1+LG+'texts/tips.json')['loadingTips']:
        text=(x if isinstance(x,str) else x['translationKey']).strip().replace('<console>','Xbox 360'); assert ' ' in text,f'not a sentence: {text}'
        if 'Paris' in text and t<7: continue
        out.append(text if isinstance(x,str) else {'tip':text,'time':int(x['screenTime'])})
    return {'loadingTips':out}
def tutorial(A,t): # the disc hunt came with TU5
    os.makedirs(A+LG+'tutorial',exist_ok=True)
    with zipfile.ZipFile(sources.tutorial(t)) as old, zipfile.ZipFile(A+LG+'tutorial/tutorial.mcsave','w') as new:
        for x in old.infolist():
            if x.is_dir() or x.filename.endswith('.DS_Store') or t<5 and x.filename=='datapacks/discs.zip': continue
            new.writestr(zipfile.ZipInfo(x.filename,(2013,1,1,0,0,0)),old.read(x))
    cp(I+'tutorial_license.txt',A+LG+'tutorial/license.txt')
    wr(A+LG+'world_templates.json',[{"buttonMessage":{"translate":"legacy.menu.play_tutorial"},"icon":"legacy:creation_list/tutorial","templateLocation":"legacy:tutorial/tutorial.mcsave","folderName":"Tutorial","directJoin":True}])
def villagers(A): # Java 1.0's farmer; today's outfits are layers on top of it, left blank
    E=A+'assets/minecraft/textures/entity/villager/'; blank=b'\x89PNG\r\n\x1a\n'+_c(b'IHDR',struct.pack('>IIBBBBB',64,64,8,6,0,0,0))+_c(b'IDAT',zlib.compress((b'\0'+b'\0'*256)*64))+_c(b'IEND',b'')
    layers=[f'type/{x}' for x in 'desert jungle plains savanna snow swamp taiga'.split()]
    for x,b in {'villager':sources.old_file('1.0','mob/villager/farmer.png'),**{x:blank for x in layers}}.items():
        os.makedirs(os.path.dirname(E+x),exist_ok=True); open(f'{E}{x}.png','wb').write(b)
def help_texts(A): # one Nether block is three Overworld blocks on the console, not eight
    k='legacy.menu.how_to_play.nether-portal_message'; text=rd(base_l+'lang/en_us.json')[k]; assert text.count('8 ')==2
    for f in glob.glob(A+LG+'lang/en_*.json'): wr(f,{**rd(f),k:text.replace('8 ','3 ')})
def help_pictures(A,t): # the sample inventories in How To Play only show what this title update has
    ok=allowed(t); shared=CORE+RP+'Rekindled Legacy Assets/'; at='assets/legacy/ui_definitions/how_to_play/'
    tabs=rd(A+LG+'creative_tab_listing.json') if t>=5 else []
    def swap(o):
        if isinstance(o,dict): return {k:swap(v) for k,v in o.items()}
        if isinstance(o,list): return [swap(x) for x in o]
        return PICTURED[o] if isinstance(o,str) and o in PICTURED and o not in ok else o
    for s in rd(A+LG+'how_to_play_sections.json'):
        name=sh(s['ui_definition']).split('/')[-1]+'.json'
        old=rd(next(x for x in(A+at+name,shared+at+name,base_l+'ui_definitions/how_to_play/'+name) if os.path.exists(x))); new=swap(old)
        if name=='creative.json':
            for e in new['elements']:
                e=e['elements']; e['creative_menu']['fakeContainer']=[sh(x) for x in tabs[0]['listing'] if isinstance(x,str)][:50]
                if not any(sh(x['id'])=='brewing' for x in tabs):
                    icons=e['tab_icons']['elements']; icons['misc']['x']=icons.pop('brewing')['x']; e['low_tabs']['amount']-=1
        if new!=old: wr(A+at+name,new)

for t in TUS:
    B=TU(t); D=B+DP+f'TU{t} Datapack/data/'; os.makedirs(B,exist_ok=True)
    for x in('global_packs/required_data/TU%d Datapack'%t,'global_packs/required_resources/TU%d Assets'%t,'kubejs'): shutil.rmtree(B+x,ignore_errors=True)
    meta(B+DP+f'TU{t} Datapack/pack.mcmeta',f'World generation, structures and loot of TU{t}',48)
    wr(D+f'rekindled/moderner_beta/settings_preset/tu{t}.json',preset(t)); P=f'rekindled:tu{t}'
    w=rd(MB+'data/moderner_beta/worldgen/world_preset/moderner_beta.json'); g=w['dimensions']['minecraft:overworld']['generator']
    g['provider_settings']={"moderner_beta:preset":P}; g['biome_source']['provider_settings']={"moderner_beta:preset":P}; g['biome_source']['cave_provider_settings']={"moderner_beta:provider":"moderner_beta:none"}
    w['dimensions']['minecraft:the_nether']['generator']['biome_source']={"type":"minecraft:fixed","biome":"minecraft:nether_wastes"}
    if t>=9: # eight pillars rising clockwise, bars on the two tallest
        spike=lambda a,d,r,h,g=False:{"centerX":math.floor(d*math.cos(a)),"centerZ":math.floor(d*math.sin(a)),"radius":r,"height":h,"guarded":g}
        SP=[spike(math.pi/4*i,40,2+i//3,73+i*3,i>=6) for i in range(8)]
        wr(D+'minecraft/worldgen/configured_feature/end_spike.json',{"type":"minecraft:end_spike","config":{"crystal_invulnerable":False,"spikes":SP}})
    if t>=5:
        fl=rd(V+'worldgen/world_preset/flat.json'); L=lambda *v:[{"block":"minecraft:"+b_,"height":h_} for b_,h_ in v]
        fl['dimensions']['minecraft:the_end']=w['dimensions']['minecraft:the_end']
        fl['dimensions']['minecraft:the_nether']['generator']={"type":"minecraft:flat","settings":{"biome":"rekindled:flat_nether","features":True,"lakes":False,"layers":L(('bedrock',1),('netherrack',31),('air',90),('netherrack',5),('bedrock',1)),"structure_overrides":["minecraft:nether_complexes"]}}
        wr(D+'minecraft/worldgen/world_preset/flat.json',fl)
    wr(D+'minecraft/worldgen/world_preset/normal.json',w); wr(D+'minecraft/tags/worldgen/world_preset/normal.json',{"replace":True,"values":["minecraft:normal"]+(["minecraft:flat"] if t>=5 else [])})
    hs='minecraft/tags/worldgen/biome/has_structure/'
    wr(D+hs+'village_plains.json',tag(E5 if t>=5 else [])); wr(D+hs+'mineshaft.json',tag(LAND[t]+OCEAN if t>=5 else [])); wr(D+hs+'stronghold.json',tag(sorted({*LAND[t],*OCEAN,'minecraft:frozen_river','minecraft:beach','minecraft:mushroom_fields'}) if t>=5 else [])); wr(D+hs+'nether_fortress.json',tag(['minecraft:nether_wastes','rekindled:flat_nether'] if t>=7 else []))
    n=rd(h+'data/minecraft/worldgen/biome/nether_wastes.json'); NO=('soul_fire','ore_magma','blackstone','ore_gold_nether','ore_quartz_nether','debris')
    n['features']=[[f for f in s if not any(x in f for x in NO)] for s in n['features']]
    if t>=9: 
        n['features'][9].append('rekindled:patch_nether_wart')
        wr(D+'rekindled/worldgen/configured_feature/patch_nether_wart.json',{"type":"minecraft:random_patch","config":{"tries":64,"xz_spread":7,"y_spread":3,"feature":{"feature":{"type":"minecraft:simple_block","config":{"to_place":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:nether_wart","Properties":{"age":"3"}}}}},"placement":[{"type":"minecraft:block_predicate_filter","predicate":{"type":"minecraft:all_of","predicates":[{"type":"minecraft:matching_blocks","blocks":"minecraft:air"},{"type":"minecraft:matching_blocks","offset":[0,-1,0],"blocks":"minecraft:soul_sand"}]}}]}}})
        wr(D+'rekindled/worldgen/placed_feature/patch_nether_wart.json',{"feature":"rekindled:patch_nether_wart","placement":[{"type":"minecraft:count","count":4},{"type":"minecraft:in_square"},{"type":"minecraft:height_range","height":{"type":"minecraft:uniform","min_inclusive":{"above_bottom":0},"max_inclusive":{"below_top":0}}},{"type":"minecraft:biome"}]})
    n['spawners']['monster']=[m for m in n['spawners']['monster'] if sh(m['type']) in('ghast','zombified_piglin') or t>=7 and sh(m['type'])=='magma_cube']; n['spawners']['creature']=[]
    wr(D+'minecraft/worldgen/biome/nether_wastes.json',n)
    if t>=5: # without lava springs, which would pour from the open ceiling
        wr(D+'rekindled/worldgen/biome/flat_nether.json',{**n,'features':[[f for f in s_ if 'spring' not in f] for s_ in n['features']]})
        wr(D+'minecraft/tags/worldgen/biome/is_nether.json',{"values":["rekindled:flat_nether"]})
    if t<5: cp(h+'data/moderner_beta/worldgen/configured_carver/beta_canyon.json',D+'moderner_beta/worldgen/configured_carver/beta_canyon.json')
    spawns(t,D)
    worldgen.fix(t,lambda rel: merged(rel,D),lambda rel,d: wr(D+rel,d),biome_ids(t))
    if t<7: wr(D+'minecraft/worldgen/template_pool/village/plains/villagers.json',E0)
    else: wr(D+'minecraft/worldgen/template_pool/village/plains/villagers.json',{"elements":[{"element":{"element_type":"minecraft:legacy_single_pool_element","location":"minecraft:village/plains/villagers/unemployed","processors":{"processors":[]},"projection":"rigid"},"weight":1}],"fallback":"minecraft:empty"})
    logs=['minecraft:oak_log','minecraft:birch_log','minecraft:spruce_log'] if t<9 else ['minecraft:oak_log']
    planks=['minecraft:oak_planks']+(['minecraft:spruce_planks','minecraft:birch_planks'] if t>=9 else [])
    for k in('item','block'): wr(D+f'minecraft/tags/{k}/oak_logs.json',tag(logs)); wr(D+f'minecraft/tags/{k}/planks.json',tag(planks))
    for n in ['simple_dungeon']+(['spawn_bonus_chest','abandoned_mineshaft','stronghold_corridor','stronghold_crossing','stronghold_library']if t>=5 else[])+(['nether_bridge']if t>=7 else[]): wr(D+f'minecraft/loot_table/chests/{n}.json',loot(t,n))
    if t>=5:
        wr(D+'minecraft/worldgen/processor_list/village_plains.json',{"processors":[{"processor_type":"minecraft:block_ignore","blocks":[{"Name":"minecraft:barrier"}]}]+([] if t>=9 else [{"processor_type":"minecraft:rule","rules":[rule('chest','air')]}])})
        wr(D+'minecraft/tags/block/climbable.json',tag(['minecraft:ladder']+(['minecraft:vine'] if t>=9 else [])))
    lv=rd(h+'data/minecraft/loot_table/blocks/oak_leaves.json')
    if t>=5: lv['pools'].append({"rolls":1,"conditions":[{"condition":"minecraft:survives_explosion"},{"condition":"minecraft:random_chance","chance":0.005}],"entries":[{"type":"minecraft:item","name":"minecraft:apple"}]})
    wr(D+'minecraft/loot_table/blocks/oak_leaves.json',lv)
    if t>=7: wr(D+'minecraft/tags/item/chicken_food.json',tag(['minecraft:wheat_seeds','minecraft:melon_seeds','minecraft:pumpkin_seeds','minecraft:nether_wart']))
    if t>=7: # Legacy Nether adds the glowstone dust, which came in TU8
        bl=rd(V+'loot_table/entities/blaze.json')
        if t>=8: bl['pools'].append({"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:glowstone_dust","functions":[{"function":"minecraft:set_count","count":{"type":"minecraft:uniform","min":0,"max":2}}]}]})
        wr(D+'minecraft/loot_table/entities/blaze.json',bl)
    if t>=5:
        wr(D+'minecraft/loot_table/chests/village_blacksmith.json',{"type":"minecraft:chest"} if t<9 else loot(t,'stronghold_corridor'))
    A=B+RP+f'TU{t} Assets/'; mm=copy.deepcopy(m); mm['pack']['description']=f'What only TU{t} looks like'; wr(A+'pack.mcmeta',mm)
    if t==1:
        for x in T1ONLY: cp(A1+'assets/minecraft/textures/'+x,A+'assets/minecraft/textures/'+x)
    if t<5:
        cp((A1 if t==1 else H+'tu3-mr/'+RP+'TU3 Assets/')+LG+'crafting_tab_listing.json',A+LG+'crafting_tab_listing.json')
        l=rd((A1 if t==1 else H+'tu3-mr/'+RP+'TU3 Assets/')+LG+'creative_tab_listing.json'); ok=allowed(t)
        for tab in l: tab['listing']=[i for i in tab['listing'] if not isinstance(i,str) or sh(i) in ok]
        wr(A+LG+'creative_tab_listing.json',[x for x in l if x['listing']])
    else: wr(A+LG+'crafting_tab_listing.json',crafting(t)); wr(A+LG+'creative_tab_listing.json',creative(t))
    pan=A1 if t<5 else I+'old/TU5 Assets/' if t<7 else I+'resources/tu7/'
    for x in('panorama_day','panorama_night'): cp(pan+LG+f'textures/gui/title/{x}.png',A+LG+f'textures/gui/title/{x}.png')
    for x,b in textures.era(t): os.makedirs(os.path.dirname(A+'assets/minecraft/textures/'+x),exist_ok=True); open(A+'assets/minecraft/textures/'+x,'wb').write(b)
    co=rd(I+'client_options.json'); co['mapsWithCoords']=t>=2; co['autoSaveCountdown']=t>=5; co['animatedCharacter']=t>=5; co['searchCreativeTab']=False
    co['lastLoadedVersion']=rd(CORE+'mods/legacy4j.bun.json')['filename'].removeprefix('Legacy4J-1.21.1-').removesuffix('-neoforge.jar') # or Play Game opens on patch notes
    wr(B+'config/modpack_defaults/config/legacy/client_options.json',co)
    if t<8: wr(A+'assets/legacy/lang/en_us.json',{"legacy.menu.store":"Download Content"})
    gp='"global_packs/required_data/'
    wr(B+'config/global_packs.toml',f'''config_version = 4
enable_system_global_packs = false
log_pack_ids = false

# Folders load in whatever order the disk gives, so these are named: the last resource pack wins
[resourcepacks]
	required = [
		"global_packs/required_resources/Rekindled Legacy Assets",
		"global_packs/required_resources/TU{t} Assets",
		"global_packs/required_resources/"
	]
	enable_builtin = []

# Data packs go the other way round: the first one wins
[datapacks]
	required = [
		{gp}TU{t} Datapack",
		{gp}Rekindled Legacy Datapack",
		{gp[:-1]}/",
		"datapacks/",
		"resourcepacks/"
	]
	optional = ["global_packs/optional_data/"]
	enable_builtin = []
''')
    wr(B+'config/reliable_remover/title_update.json',{"action":"remove","mod":["minecraft"],"not":{"items":sorted('minecraft:'+x for x in {*allowed(t),'air','filled_map','white_banner'})}})
    wr(B+'config/modpack_defaults/config/l4jaddons-client.json',{"achievementToast":"xbox_360","controllerKeyboard":"xbox_360","controllerDiagram":"xbox_360","legacyUiProfile":f"tu{t}","legacyControls":True,"oldGlassRendering":True,"twoDHeads":True,"tu1Sky":t==1,"legacyPotionCreativeStorage":t>=7})
    wr(B+'config/modpack_defaults/config/l4jaddons-common.json',{"lavaSpawnProtection":t>=2,"oakBoat":True,"starterMapOpen":True})
    if t<7: cp(I+'textures/moon.png',A+'assets/minecraft/textures/environment/moon_phases.png')
    if t>=9: wr(A+'assets/minecraft/sounds.json',{"music.nether.nether_wastes":{"replace":True,"sounds":[{"name":"music/game/nether/"+x,"stream":True} for x in('concrete_halls','dead_voxel')]},"music.end":{"replace":True,"sounds":[{"name":"music/game/end/the_end","stream":True}]},"music.dragon":{"replace":True,"sounds":[{"name":"music/game/end/the_end","stream":True}]}})
    wr(A+LG+'texts/tips.json',tips(t))
    tree(I+f'resources/tu{t}',A)
    if t>=7: enchanting(A); brewing(A)
    tree(I+f'mobs/data/tu{t}',D); tree(I+f'items/tu{t}/data',D); tree(I+f'items/tu{t}/assets',A+'assets')
    help_pictures(A,t); help_texts(A)
    old_shapes(A,t)
    tutorial(A,t)
    if t>=7: villagers(A)
    if t<5: wr(A+'assets/l4jaddons/lang/en_us.json',{'l4jaddons.move':'Move'})
    for x in(f'tu{t}_sounds',f'tu{t}_sounds_optional'):
        f=I+f'mobs/assets/{x}.json'; o=A+'assets/minecraft/sounds.json'
        if os.path.exists(f): wr(o,{**(rd(o) if os.path.exists(o) else {}),**rd(f)})
    names=rd(I+'mobs/assets/tu9_lang_en_us.json') if t>=9 else {}
    if t<7: names.update({'item.minecraft.wheat_seeds':'Seeds','block.minecraft.fern':'Tall Grass'})
    if t<5: names['block.minecraft.grass_block']='Grass'
    for f in glob.glob(A+'assets/minecraft/lang/en_*.json'): x={**rd(f),**names}; x['block.minecraft.petrified_oak_slab']='Wooden Slab'; wr(f,x)
    for x in('server','common','client'): cp(I+f'goldenagecombat/tu{t}/goldenagecombat-{x}.toml',B+f'config/modpack_defaults/config/goldenagecombat-{x}.toml')
    wr(B+'config/modpack_defaults/config/nostalgic_tweaks/nostalgic_tweaks.json',tweaks(t))
    wr(B+'config/modpack_defaults/config/legacy/common.json',{"legacyCombat":True,"legacySwordBlocking":t>=5,"squaredViewDistance":True})
q=lambda v,i:'\n'.join(__import__('textwrap').wrap(' '.join(v),108,initial_indent=i,subsequent_indent=i,break_on_hyphens=False,break_long_words=False))
tbl=lambda T:'{\n'+',\n'.join(f"  {k}: `\n{q(v,'    ')}\n  `" for k,v in T.items())+'\n}'
K={}
K['startup_scripts/content.js']='''// priority: 90
// What each title update added, by minecraft.wiki's Xbox 360 Edition changelogs.
// Everything from Minecraft that isn't listed here is taken out of the game.

const ITEMS = '''+tbl(ADDED)+'''

const MOBS = '''+tbl(MOBS)+'''

function until(table) {
  let found = {}
  Object.keys(table).forEach(added => {
    if (Number(added) > global.TU) return
    table[added].trim().split(/\\s+/).forEach(name => { found[name] = true })
  })
  return found
}

const items = until(ITEMS)
const mobs = until(MOBS)
items.air = items.filled_map = true

function inEra(table, id) {
  let parts = String(id).split(':')
  return parts[0] != 'minecraft' || table[parts[1]] === true
}

global.hasItem = id => inEra(items, id)
global.hasMob = id => inEra(mobs, id)
'''
K['server_scripts/recipes.js']='''const STATIONS = ['blasting', 'smoking', 'campfire_cooking', 'stonecutting', 'smithing_transform', 'smithing_trim']

const LATER = [
  'mossy_stone_bricks_from_vine', 'mossy_stone_bricks_from_moss_block', 'cracked_stone_bricks',
  'mossy_cobblestone_from_vine', 'mossy_cobblestone_from_moss_block', 'stick_from_bamboo_item',
  'dried_kelp', 'honey_bottle', 'enchanted_golden_apple'
]

ServerEvents.recipes(event => {
  const tu = global.TU

  STATIONS.forEach(type => event.remove({ type: `minecraft:${type}` }))
  LATER.forEach(id => event.remove({ id: `minecraft:${id}` }))
  if (tu < 6) event.remove({ id: 'minecraft:pumpkin_seeds' })

  event.forEachRecipe({}, recipe => {
    let id = String(recipe.getId())
    let type = String(recipe.getType())
    if (type.includes('crafting_special')) {
      if (tu < 7 || !type.endsWith('repairitem')) event.remove({ id: id })
    } else if (!global.hasItem(recipe.getOriginalRecipeResult().id)) {
      event.remove({ id: id })
    }
  })

  const gold = tu < 6 ? 'minecraft:gold_block' : 'minecraft:gold_ingot'
  event.shaped('minecraft:golden_apple', ['###', '#A#', '###'], { '#': gold, A: 'minecraft:apple' }).id('minecraft:golden_apple')

  if (tu < 5) event.shaped('minecraft:mushroom_stew', ['R', 'B', 'O'], { R: 'minecraft:red_mushroom', B: 'minecraft:brown_mushroom', O: 'minecraft:bowl' }).id('minecraft:mushroom_stew')

  if (tu < 9) event.shapeless('minecraft:stone_button', ['minecraft:stone', 'minecraft:stone']).id('minecraft:stone_button')

  event.shaped(`${tu < 9 ? 1 : 3}x minecraft:oak_sign`, ['###', '###', ' / '], { '#': '#minecraft:planks', '/': 'minecraft:stick' }).id('minecraft:oak_sign')

  const slabs = {
    stone_slab: ['smooth_stone_slab', 'stone', 1],
    cobblestone_slab: ['cobblestone_slab', 'cobblestone', 1],
    sandstone_slab: ['sandstone_slab', 'sandstone', 1],
    oak_slab: ['oak_slab', 'oak_planks', 1],
    brick_slab: ['brick_slab', 'bricks', 5],
    stone_brick_slab: ['stone_brick_slab', 'stone_bricks', 5]
  }
  Object.keys(slabs).forEach(id => {
    let slab = slabs[id]
    if (tu >= slab[2]) event.shaped(`${tu < 9 ? 3 : 6}x minecraft:${slab[0]}`, ['###'], { '#': `minecraft:${slab[1]}` }).id(`minecraft:${id}`)
  })

  if (tu >= 7) {
    event.shapeless('minecraft:glistering_melon_slice', ['minecraft:melon_slice', 'minecraft:gold_nugget']).id('minecraft:glistering_melon_slice')
    event.shaped('6x minecraft:nether_brick_fence', ['###', '###'], { '#': 'minecraft:nether_bricks' }).id('minecraft:nether_brick_fence')
  }
})
'''
K['server_scripts/era.js']='''EntityEvents.checkSpawn(event => {
  if (event.entity.living && !global.hasMob(event.entity.type)) event.cancel()
})

EntityEvents.spawned(event => {
  const entity = event.entity
  if (entity.living && !entity.player && entity.type != 'minecraft:armor_stand' && !global.hasMob(entity.type)) event.cancel()
})
'''
K['server_scripts/mobs.js']='''// Mobs came full grown and bare handed, without the gear, perks or grudges they got later
const ARMED = { 'minecraft:skeleton': 'minecraft:bow', 'minecraft:zombified_piglin': 'minecraft:golden_sword' }
const UNDEAD = ['minecraft:zombie', 'minecraft:zombified_piglin']
const WILD = ['NATURAL', 'CHUNK_GENERATION']

EntityEvents.spawned(event => {
  const mob = event.entity
  if (!mob.living || mob.player || mob.type == 'minecraft:armor_stand') return
  const type = String(mob.type)

  if (UNDEAD.includes(type)) {
    mob.setBaby(false)
    mob.setCanBreakDoors(false)
    mob.getAttribute('minecraft:zombie.spawn_reinforcements').setBaseValue(0)
    mob.getAttribute('minecraft:zombie.spawn_reinforcements').removeModifiers()
    mob.getAttribute('minecraft:generic.max_health').removeModifiers()
  } else if (type == 'minecraft:villager') {
    mob.setBaby(false)
  } else if (mob.animal && mob.baby && WILD.includes(String(mob.spawnType))) {
    mob.setAge(0)
  }
  if (!mob.monster) return

  mob.setCanPickUpLoot(false)
  if (type == 'minecraft:spider') mob.removeAllEffects()
  let slots = ['head', 'chest', 'legs', 'feet', 'offhand', 'mainhand']
  slots.forEach(slot => mob.setItemSlot(slot, slot == 'mainhand' && ARMED[type] ? ARMED[type] : 'minecraft:air'))
})

// Zombies left villagers alone
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent', event => {
  const target = event.newAboutToBeSetTarget
  if (target && target.type == 'minecraft:villager') event.setCanceled(true)
})

// Mineshaft loot lay in plain chests until carts took over in 1.5
EntityEvents.spawned('minecraft:chest_minecart', event => {
  const cart = event.entity
  const table = cart.lootTable
  if (!table) return
  const level = event.level
  const pos = cart.blockPosition()
  const seed = cart.lootTableSeed
  event.server.scheduleInTicks(1, () => {
    level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2)
    let chest = level.getBlockEntity(pos)
    if (chest) chest.setLootTable(table, seed)
  })
  event.cancel()
})
'''
K['server_scripts/stronghold.js']='''// Strongholds had no portal room before 1.0, so TU5's corridor to it ends in stone
const BuiltInRegistries = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries')
const PORTAL_ROOM = 'minecraft:shpr'

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (global.TU >= 7 || !event.isNewChunk()) return
  const rooms = []
  event.chunk.getAllStarts().values().forEach(start => {
    start.pieces.forEach(piece => {
      if (String(BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.type)) == PORTAL_ROOM) rooms.push(piece.boundingBox)
    })
  })
  if (!rooms.length) return

  const level = event.level
  level.server.scheduleInTicks(20, () => rooms.forEach(room => {
    for (let x = room.minX(); x <= room.maxX(); x++) {
      for (let y = room.minY(); y <= room.maxY(); y++) {
        for (let z = room.minZ(); z <= room.maxZ(); z++) level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 18)
      }
    }
  }))
})
'''
K['server_scripts/borders.js']='''// The console's edges: 864 blocks across, a third of that in the Nether behind bedrock, 192 in the End
const SIZES = { 'minecraft:overworld': 864, 'minecraft:the_nether': 288, 'minecraft:the_end': 192 }
const BorderPacket = Java.loadClass('net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket')
const DragonFight = Java.loadClass('net.minecraft.world.level.dimension.end.EndDragonFight')
const FightData = Java.loadClass('net.minecraft.world.level.dimension.end.EndDragonFight$Data')
const Optional = Java.loadClass('java.util.Optional')
const ArrayList = Java.loadClass('java.util.ArrayList')
const NETHER_EDGE = 144

ServerEvents.loaded(event => {
  const server = event.server
  const levels = [server.overworld()]
  server.allLevels.forEach(level => { if (level != levels[0]) levels.push(level) })
  levels.forEach(level => {
    let size = SIZES[String(level.dimension)]
    if (!size) return
    let border = level.worldBorder
    border.setCenter(0, 0)
    border.setSize(size)
    border.setWarningBlocks(0)
    border.setWarningTime(0)
  })

  // No gateways: the islands they lead to lie past the edge
  const end = server.getLevel('minecraft:the_end')
  const fight = end && end.dragonFight
  if (!fight) return
  const old = fight.saveData()
  end.setDragonFight(new DragonFight(end, end.seed, new FightData(old.needsStateScanning(), old.dragonKilled(), old.previouslyKilled(), old.isRespawning(), old.dragonUUID(), old.exitPortalLocation(), Optional.of(new ArrayList()))))
})

// The game only ever tells players about the Overworld's border
const sendBorder = player => player.connection.send(new BorderPacket(player.level.worldBorder))
PlayerEvents.loggedIn(event => sendBorder(event.player))
PlayerEvents.respawned(event => sendBorder(event.player))
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerChangedDimensionEvent', event => sendBorder(event.entity))

PlayerEvents.tick(event => {
  const player = event.player
  if (player.tickCount % 20 != 0 || player.spectator) return
  const border = player.level.worldBorder
  if (border.isWithinBounds(player.x, player.z)) return
  const back = border.clampToBounds(player.x, player.y, player.z)
  player.server.runCommandSilent(`execute in ${player.level.dimension} run tp ${player.username} ${back.x} ${back.y} ${back.z}`)
})

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (!event.isNewChunk() || event.level.dimension != 'minecraft:the_nether') return
  const chunk = event.chunk
  const minX = chunk.pos.minBlockX
  const minZ = chunk.pos.minBlockZ
  const last = NETHER_EDGE - 16
  if (Math.max(minX, minZ) > last || Math.min(minX, minZ) < -NETHER_EDGE) return
  if (Math.max(minX, minZ) != last && Math.min(minX, minZ) != -NETHER_EDGE) return

  const bedrock = Blocks.BEDROCK.defaultBlockState()
  const sections = chunk.sections
  for (let x = 0; x < 16; x++) {
    for (let z = 0; z < 16; z++) {
      let depth = Math.min(minX + x + NETHER_EDGE, NETHER_EDGE - 1 - minX - x, minZ + z + NETHER_EDGE, NETHER_EDGE - 1 - minZ - z)
      if (depth > 4) continue
      for (let y = 0; y < sections.length * 16; y++) {
        if (depth <= Math.floor(Math.random() * 5)) sections[y >> 4].setBlockState(x, y & 15, z, bedrock, false)
      }
    }
  }
})
'''
K['server_scripts/end_lock.js']='''// The End opened in TU9
BlockEvents.rightClicked('minecraft:end_portal_frame', event => {
  if (global.TU < 9 && event.item.id == 'minecraft:ender_eye') event.cancel()
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent', event => {
  if (global.TU < 9 && event.dimension.location() == 'minecraft:the_end') event.setCanceled(true)
})
'''
K['startup_scripts/stacks.js']='''ItemEvents.modification(event => {
  const tu = global.TU
  const stack = (id, size) => event.modify(id, item => { item.maxStackSize = size })

  if (tu >= 6) stack('minecraft:cake', 64)
  if (tu < 9) {
    stack('minecraft:oak_sign', 1)
    stack('minecraft:bucket', 1)
  } else {
    stack(/^minecraft:.+_spawn_egg$/, 16)
  }
})
'''
K['startup_scripts/mining.js']='''// Until TU5 these broke no faster with the right tool than by hand
const Tool = Java.loadClass('net.minecraft.world.item.component.Tool')
const Rule = Java.loadClass('net.minecraft.world.item.component.Tool$Rule')
const TIERS = ['wooden', 'stone', 'iron', 'golden', 'diamond']
const SLOW = {
  axe: `crafting_table oak_fence oak_door oak_stairs oak_trapdoor oak_sign oak_wall_sign oak_pressure_plate
    note_block jukebox ladder carved_pumpkin jack_o_lantern`,
  pickaxe: 'diamond_block gold_block iron_block dispenser furnace iron_door spawner obsidian redstone_ore',
  shovel: 'soul_sand'
}

ItemEvents.modification(event => {
  if (global.TU >= 5) return
  Object.keys(SLOW).forEach(kind => {
    const blocks = SLOW[kind].split(/\\s+/).map(name => Block.getBlock(`minecraft:${name}`))
    const slow = Rule['overrideSpeed(java.util.List,float)'](blocks, 1)
    TIERS.forEach(tier => event.modify(`minecraft:${tier}_${kind}`, item => {
      const tool = item.get('minecraft:tool')
      const rules = [slow]
      tool.rules().forEach(rule => { rules.push(rule) })
      item.set('minecraft:tool', new Tool(rules, tool.defaultMiningSpeed(), tool.damagePerBlock()))
    }))
  })
})

BlockEvents.modification(event => {
  if (global.TU < 5) event.modify('minecraft:obsidian', block => { block.destroySpeed = 10 })
})
'''
K['server_scripts/behaviour.js']='''// Pearls couldn't be thrown until TU7
ItemEvents.rightClicked('minecraft:ender_pearl', event => {
  if (global.TU < 7) event.cancel()
})

// Nether wart only grew in the Nether until TU9
BlockEvents.randomTick('minecraft:nether_wart', event => {
  if (global.TU < 9 && event.level.dimension != 'minecraft:the_nether') event.cancel()
})

// Fences couldn't be stacked until TU3, or hold a pressure plate until TU5
BlockEvents.placed(event => {
  if (event.block.down.id != 'minecraft:oak_fence') return
  const id = event.block.id
  if (global.TU < 3 && id == 'minecraft:oak_fence') event.cancel()
  if (global.TU < 5 && id.endsWith('_pressure_plate')) event.cancel()
})

// Leaves placed by a player decayed like any others until TU5
BlockEvents.placed(event => {
  if (global.TU < 5 && event.block.id.endsWith('_leaves')) event.block.set(event.block.id, { persistent: 'false' })
})

// Lightning didn't charge creepers until TU5
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent', event => {
  if (global.TU < 5 && event.entity.type == 'minecraft:creeper') event.setCanceled(true)
})
'''
K['client_scripts/hud.js']='''// With hunger off, Nostalgic Tweaks draws its own armour and air bars. Legacy4J moves
// them sideways without its HUD scale and never undoes it, which drags the hearts along.
const LegacyRenderUtil = Java.loadClass('wily.legacy.util.client.LegacyRenderUtil')
const LAYER = 'net.neoforged.neoforge.client.event.RenderGuiLayerEvent'
const HEARTS = Java.loadClass('wily.factoryapi.util.FactoryGuiElement').PLAYER_HEALTH
const ANCHORS = { 'nostalgic_tweaks:armor': 90, 'nostalgic_tweaks:air': -100 }

NativeEvents.onEvent('lowest', `${LAYER}$Pre`, event => {
  const anchor = ANCHORS[String(event.name)]
  if (anchor === undefined) return
  if (!HEARTS.isVisible(Client.gui)) return event.setCanceled(true)
  const graphics = event.guiGraphics
  const pose = graphics.pose()
  const hud = (key, fallback) => Client.gui.getFloat(`hud.${key}`, fallback)
  const legacyShift = (graphics.guiWidth() / 2 + anchor) * (1 - LegacyRenderUtil.getHUDScale() / 3)
  pose.pushPose()
  pose.translate(hud('translateX', 0), hud('translateY', 0), 0)
  pose.scale(hud('scaleX', 1), hud('scaleY', 1), 1)
  pose.translate(hud('scaledTranslateX', 0) - legacyShift, hud('scaledTranslateY', 0), 0)
})

NativeEvents.onEvent('highest', `${LAYER}$Post`, event => {
  if (ANCHORS[String(event.name)] !== undefined) event.guiGraphics.pose().popPose()
})
'''
K['client_scripts/achievements.js']='''NativeEvents.onEvent('net.neoforged.neoforge.client.event.ScreenEvent$Opening', event => {
  if (Client.player && String(event.newScreen).includes('InventoryScreen')) Client.player.sendData('rekindled:inventory_opened')
})
'''
K['server_scripts/achievements.js']='''const CREATIVE = 'rekindled.creative'
const unlock = (player, name) => {
  if (!player.creative && !player.tags.contains(CREATIVE)) player.unlockAdvancement(`minecraft:minecraft/${name}`)
}
const rideStarts = {}

NetworkEvents.dataReceived('rekindled:inventory_opened', event => unlock(event.player, 'takinginventory'))

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.AnimalTameEvent', event => {
  if (event.animal.type != 'minecraft:wolf') return
  const data = event.tamer.persistentData
  data.putInt('wolvesTamed', data.getInt('wolvesTamed') + 1)
  if (data.getInt('wolvesTamed') >= 5) unlock(event.tamer, 'leaderofthepack')
})

PlayerEvents.tick(event => {
  const player = event.player
  if (player.tickCount % 20 != 0) return
  // A world that has been in Creative mode never earns achievements again
  const world = event.server.persistentData
  if (player.creative) world.putBoolean('creative', true)
  if (world.getBoolean('creative')) player.addTag(CREATIVE)
  const vehicle = player.vehicle
  if (!vehicle || vehicle.type != 'minecraft:minecart') return delete rideStarts[player.uuid]
  const start = rideStarts[player.uuid] || (rideStarts[player.uuid] = { x: player.x, z: player.z })
  if (Math.hypot(player.x - start.x, player.z - start.z) >= 500) unlock(player, 'onarail')
})
'''
K['server_scripts/world.js']='''const RULES = ['doInsomnia', 'doPatrolSpawning', 'doTraderSpawning', 'doWardenSpawning']

ServerEvents.loaded(event => {
  const server = event.server
  if (server.persistentData.rekindled) return
  server.persistentData.rekindled = true

  RULES.forEach(rule => server.runCommandSilent(`gamerule ${rule} false`))
  if (global.TU < 5) server.runCommandSilent('gamerule showDeathMessages false')
})
'''
for f in glob.glob(I+'kubejs/*/*.js'): K['/'.join(f.split('/')[-2:])]=open(f).read()
END={9:'''// The console's End was smaller, so the way in lies at 60, 60 and not past the edge at 100, 0
const EndPlatform = Java.loadClass('net.minecraft.world.level.levelgen.feature.EndPlatformFeature')

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerChangedDimensionEvent', event => {
  const player = event.entity
  const level = player.level
  if (level.dimension != 'minecraft:the_end' || Math.abs(player.x - 100) > 3 || Math.abs(player.z) > 3) return
  EndPlatform.createEndPlatform(level, new BlockPos(60, 49, 60), true)
  const run = command => level.server.runCommandSilent(`execute in minecraft:the_end run ${command}`)
  run(`tp ${player.username} 60.5 49 60.5 90 0`)
  run('fill 98 48 -2 102 48 2 air replace obsidian')
})
'''}
for t in TUS:
    for n,x in K.items(): wr(TU(t)+'kubejs/'+n,x)
    wr(TU(t)+'kubejs/startup_scripts/title_update.js',f'// priority: 100\nglobal.TU = {t}\n')
    if t in END: wr(TU(t)+'kubejs/server_scripts/the_end.js',END[t])
json.dump({'ADDED':ADDED,'MOBS':MOBS},open(sources.CACHE+'content.json','w'))
for t in TUS: print(t,len(allowed(t)),'items; crafting',[len(x['listing']) for x in rd(TU(t)+RP+f'TU{t} Assets/'+LG+'crafting_tab_listing.json') if isinstance(x,dict)],'creative',[(sh(x['id']),len(x['listing'])) for x in rd(TU(t)+RP+f'TU{t} Assets/'+LG+'creative_tab_listing.json')])
have={sh(i) for x in creative(9) for i in x['listing'] if isinstance(i,str)}; print('allowed but in no creative tab:',sorted(allowed(9)-have-{'potion','splash_potion'}))
