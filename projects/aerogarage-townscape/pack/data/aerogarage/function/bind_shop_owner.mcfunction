# Call as the intended player AFTER placing the structure at its documented coordinates.
# The snapshot deliberately omits the old operator's UUID.
data modify block 34 72 8 OwnerUUID set from entity @s UUID
data modify block 45 72 8 OwnerUUID set from entity @s UUID
# Merchant seats use Create's live spawn logic, rather than importing passenger NBT.
execute if block 33 71 7 create:white_seat unless entity @e[type=create:seat,x=33,y=71,z=7,dx=0,dy=0,dz=0] run summon create:seat 33.5 71.1 7.5 {Passengers:[{id:"minecraft:villager",CustomName:'{"text":"一号店店员"}',NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[-90f,0f]}]}
execute if block 46 71 7 create:white_seat unless entity @e[type=create:seat,x=46,y=71,z=7,dx=0,dy=0,dz=0] run summon create:seat 46.5 71.1 7.5 {Passengers:[{id:"minecraft:villager",CustomName:'{"text":"邻里店店员"}',NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[90f,0f]}]}
