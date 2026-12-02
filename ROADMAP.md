# Feuille de route

## Fait (0.1)

- Races, mana, 22 sorts, maîtrise, muei, incantations vocales FR/EN, création de sorts, grimoire, HUD,
  objets, butin, commandes, tests unitaires.

## Ensuite

1. **Modèles 3D Blockbench** : ~~bâtons~~ (faits, sources dans `blockbench/`), cristal, manuel. Le serveur MCP
   Blockbench est déclaré dans `.mcp.json` (`http://localhost:3000/bb-mcp`) : lancer Blockbench avec le
   plugin MCP avant la session.
2. Essais en jeu et équilibrage (dégâts, coûts, croissance du mana, chances du muei).
3. Sons propres aux sorts (incantation, charge, impact).
4. Gametests Fabric pour le lancer côté serveur.

## Après tout le reste (demandé)

- **Cercles magiques** : des cercles à tracer au sol (bloc ou craie), qui amplifient ou stockent un sort.
- **Cercles de téléportation** : des paires de cercles reliés, comme ceux des labyrinthes du roman.
