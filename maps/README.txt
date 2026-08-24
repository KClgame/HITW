HITW classic — Paper-ready world
================================

This is a normal overworld save. The MCC dimension mcc:game-2 was copied
into minecraft:overworld so Paper can load it as level-name=classic.

Built from: E:\HMCL\versions\26.2-Fabric\saves\classic
Canonical copy: E:\Plugin\hitw\maps\classic
Launcher copy:  E:\HMCL\versions\26.2-Fabric\saves\classic-server

The original Fabric save is untouched.

Swap onto the test server
-------------------------
1. Stop the Paper server.
2. Backup then replace:

   rmdir /s /q E:\Plugin\hitw\run\classic
   xcopy /e /i /y E:\Plugin\hitw\maps\classic E:\Plugin\hitw\run\classic

3. server.properties:
     level-name=classic

4. plugins/Hitw/config.yml:
     arena.world: classic

   (not classic_mcc_game-2 — that name is the old custom dimension)

5. Start the server. Stand on the 12x12 min corner, /hitw setorigin
   if origin drifted.

Rebuild this folder after editing the Fabric save:

   python E:\Plugin\hitw\scripts\prepare_classic_save.py
