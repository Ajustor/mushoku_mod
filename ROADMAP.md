# Feuille de route

## Fait (0.1)

- Races, mana, sorts, maîtrise, muei, incantations vocales FR/EN, création de sorts, grimoire, HUD,
  objets, butin, commandes, tests unitaires.

## Fait depuis (décembre 2026)

### Lancer
- Les sorts durent tant que la touche d'incantation est tenue et qu'il reste du mana (`Casting.Channel`,
  `MagicTasks.sustain`). Les sorts instantanés (foudre, explosions, purification) se répètent tant qu'on
  maintient la touche.
- Les effets se forment au fil des mots prononcés (`ChantProgress`) : rien n'apparaît avant le premier mot.
- Projectiles chargés (`Charging`) : charge illimitée, sans départ automatique. Le tir grossit, puis se
  compresse et devient plus dense. HUD du pourcentage de charge au-dessus de l'inventaire. Le tir se forme
  pendant l'incantation.
- Les sorts de feu et de terre abîment le terrain (`Terrain` : cratères, tunnels, brûlures). Les gros
  cratères sont creusés par tranches, pour éviter le lag.
- Météo magique (`MagicWeather`) : pluie et orage pour les grands sorts d'eau, ciel dégagé pour les grands
  sorts de feu.

### Sorts fidèles à l'anime
- Canon de pierre (obus qui vrille et perce le sol), Boule d'eau, Mur de terre, Bourbier,
  Flamme d'Exode, Cumulonimbus, Foudre, Tornade, Lame d'air, Lance de glace (le sol gèle), Barrière,
  Soins.
- Mur de feu (rideau de flammes qui brûle et repousse), Cascade (colonne d'eau qui noie le sol),
  Bourrasque (anneaux de vent), Boule de feu (comète de flammes).
- Nouveaux sorts : **Électrique** (arcs qui bondissent d'ennemi en ennemi), **Nova de givre** (onde de
  gel, pics de glace), **Brume** (brouillard où le mage se fond).

### Rendu
- Effets 3D dessinés par le client (`Fx` côté serveur, `client/fx/WorldFxRenderer`) : spirales, ondes de
  choc, vrille, cône de flammes, éclair, lame, dôme, hélice, cascade, rideau de flammes, bourrasque,
  comète, arc électrique, brume.
- **Shaders GLSL propres au mod** (`assets/mushoku/shaders/core/fx.vsh|fsh`, `client/fx/MkRenderTypes`).
  Il y a six matières : lumière, feu, énergie, vent, eau, brume.
  - Les pipelines sont inscrits dans la liste de compilation du jeu par les mixins
    `RenderPipelinesAccessor` et `RenderTypeAccessor`.
  - Attention : en 26.3 la profondeur est inversée, il faut donc le test `GREATER_THAN_OR_EQUAL`.

## Ensuite

1. **Déformation de l'air par la chaleur** derrière l'Exode, autour du Canon de pierre et de la lame
   d'air. Il faudrait rendre les effets dans une image séparée, puis appliquer un post-traitement. L'API
   de 26.3 n'a rien de public pour ça : c'est risqué.
2. **Autres sorts de l'œuvre**, en vérifiant leurs noms et leurs rangs (le wiki fandom refuse les accès
   automatiques). Pistes :
   - la magie de perturbation de Rudeus (annuler un sort adverse) ;
   - d'autres sorts de terre et de vent ;
   - les rangs Saint et Roi des écoles qui n'en ont pas.
3. Essais en jeu et équilibrage : dégâts, coûts (Électrique se répète toutes les 6 ticks), croissance du
   mana, chances du muei.
4. **Modèles 3D Blockbench** : ~~bâtons~~ (faits, sources dans `blockbench/`), cristal, manuel.
   - Le serveur MCP Blockbench est déclaré dans `.mcp.json` (`http://localhost:3000/bb-mcp`).
   - Lancer Blockbench avec le plugin MCP avant la session.
5. Sons propres aux sorts : incantation, charge, impact. Ne jamais reprendre les sons ou assets de
   god-wand, qui sont sous « All Rights Reserved » ; seules les idées et le code MIT peuvent servir.
6. Gametests Fabric pour le lancer côté serveur.

## Après tout le reste (demandé)

- **Cercles magiques** : des cercles à tracer au sol (bloc ou craie), qui amplifient ou stockent un sort.
- **Cercles de téléportation** : des paires de cercles reliés, comme ceux des labyrinthes du roman.
