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

### Personnages du roman
- 14 personnages, chacun avec son modèle et sa texture (pixel art original), générés par
  `tools/characters.py`. Les `.bbmodel` dans `blockbench/characters/` peuvent être retouchés dans
  Blockbench, puis exportés avec `python tools/characters.py --export`. Un nom en argument ne régénère
  que ce personnage.
- Le modèle du jeu est chargé depuis `character_models/<id>.json` (`client/character/CharacterModels`).
- Les animations dépendent du nom des os (`CharacterModel`) : tresses et cheveux, jupe, chapeau, cape,
  oreilles, queue, bras en plus. Il y a aussi la respiration et la pose d'incantation.
- Rôles (`NovelCharacter`) :
  - **maîtres** (Roxy, Zenith, Sylphie, Rudeus, et les cinq professeurs de l'académie) : ils enseignent leur programme de sorts, un sort après l'autre,
    quand le précédent atteint une maîtrise de 20 ;
  - **compagnons** (Paul, Aisha, Roxy, Ghislaine, Ruijerd, Eris, Sylphie) : accroupi + clic pour
    recruter, puis pour attendre ou suivre ;
  - **boss** (Orsted, Badigadi, Perugius) : neutres jusqu'au premier coup. Barre de vie visible à 32
    blocs, seconde phase à mi-vie (onde de choc, vitesse, force, sorts à distance), régénération hors
    combat ;
  - **habitants** (Lilia, Norn, Kishirika…) : ils parlent.
- Baguettes et bâtons inspirés de l'anime (`tools/staves.py`, sources dans `blockbench/`) :
  - baguette de fin d'apprentissage, qu'un maître offre une seule fois quand le programme est fini ;
  - baguette de l'université de Ranoa ;
  - bâton de Roxy à crosse ;
  - bâton de guérisseuse (Zenith) ;
  - Aqua Heartia (rang `RELIC`).

  Aisha tient la baguette.
- Commerce (`CharacterTrades`) : un clic sur un habitant ouvre l'écran d'échange des villageois. Les stocks
  se refont chaque jour.
  - Paul vend des armes ;
  - Zenith, des remèdes ;
  - Lilia, la cuisine de la maison ;
  - Norn, des douceurs ;
  - Aisha, du matériel de mage ;
  - Kishirika, trois parchemins de sorts tirés au hasard ;
  - les Migurd, des billets de traversée et de quoi vivre ;
  - Zenith, Aisha, les Migurd et Kishirika vendent aussi des traités de théorie.
- Apparition naturelle (`CharacterSpawns`, `CharacterRoster`). Chaque personnage est unique dans le monde
  et revient après sa mort.
  - La famille Greyrat apparaît près des villages ; Roxy et Sylphie en forêt ; Eris en plaine ; Ghislaine
    en jungle ou en savane.
  - Ruijerd et Badigadi apparaissent dans les badlands ou le désert, Kishirika sur le continent démon, et
    Perugius sur les sommets.
  - Orsted apparaît la nuit, n'importe où.
  - Les boss ne viennent qu'après le 3e jour.
- Pouvoirs (`CharacterPowers`) :
  - Kishirika donne un **œil démoniaque** (accroupi + clic), pour toujours (`DemonEye`, gardé à la mort) :
    30 % d'esquiver un coup, et une icône dans le HUD ;
  - Perugius appelle ses familiers ;
  - Orsted défait les sorts lancés à moins de 10 blocs de lui ;
  - Badigadi se régénère et se relève une fois quand on l'abat.

### Continent démon
- Une dimension à part (`DemonContinent`), car Fabric ne permet pas d'ajouter des biomes à l'Overworld.
  On y va avec un **billet de traversée** (vendu par Aisha et les Migurd), qui ramène aussi.
- Cinq biomes (`tools/demon_continent.py`) : terres désolées, hauts plateaux, forêt démoniaque, royaume
  démon (ciel violet) et mer.
- Peuples : Migurd (commerçants), guerriers démons (neutres) et brutes démoniaques (hostiles).

### Guilde des aventuriers
- Un **tableau de guilde** (bloc) : on s'inscrit, on reçoit une carte d'aventurier.
- Rangs F à S, gagnés avec les points des quêtes rendues (`guild/`).
- Quêtes du jour (chasse ou récolte), trois au plus en cours, récompense en émeraudes. On peut les
  abandonner.

### Académie de magie
- La **grande académie** (`tools/academy.py`, structure `mushoku:magic_academy`) : rare, seule en plaine,
  prairie ou forêt. Une tour d'entrée, un couloir, cinq salles de classe et une salle d'étude.
- Un **professeur par école** (feu, eau, vent, terre, soin), chacun dans sa classe. Ils enseignent toute
  leur école, jusqu'aux sorts Saint et Roi, comme les maîtres. À la fin du programme, ils offrent la
  baguette de Ranoa. Le feu a enfin son maître.
- La **bibliothèque** : des bibliothèques sculptées rangent un **tome** de chaque sort du mod, plus tous les
  traités et le manuel. Il y a une colonne par école, sous la bannière de sa couleur.
  - Le tome (`spell_tome`) enseigne son sort sans se consumer : on peut le relire, le prêter, le ranger.
  - Les prérequis de maîtrise s'appliquent toujours : les sorts Saint et Roi restent à mériter.
  - La liste des sorts est lue dans `Spells.java` : un nouveau sort entre dans la bibliothèque quand on
    relance `tools/academy.py`.
- L'**école de magie** des villages (`Academies`) : une salle de classe dans le style du village, un
  professeur, et les tomes débutants et intermédiaires de son école.
- Test : `AcademyTest`.

### Théorie de la magie
- Dix **traités** (`Theory`, `TheoryBookItem`, `tools/theory_books.py`) qui s'ouvrent dans le lecteur de
  livres : introduction, une par école (feu, eau, vent, terre, guérison, barrière, purification), formes,
  grandeur. Ils donnent les règles, les mots-clés et un exemple d'incantation.
- La lecture apprend le traité pour toujours. Pour composer un sort dans le grimoire, il faut :
  - l'introduction et le traité de l'école ;
  - les formes, pour une école d'attaque ;
  - la grandeur, pour un sort amplifié.
- Où les trouver :
  - les maîtres les offrent en enseignant (la grandeur, à la fin du programme) ;
  - des habitants les vendent ;
  - on peut les copier à l'établi (livre, cristal magique et un ingrédient de l'école).
- `TheoryBooksTest` vérifie que chaque exemple des traités compose bien le sort qu'il enseigne.

### Escrime
- Trois styles et six techniques (`sword/`) : style du Dieu de l'Épée (Taille éclair, **Épée de lumière**),
  style du Dieu de l'Eau (**Flux**, Remous), style du Dieu du Nord (Feinte, Saut du Nord).
- Paul, Ghislaine et Eris les enseignent à qui vient les voir l'épée à la main. La technique avancée
  demande 20 % de maîtrise de celle de base.
- Touche R : la technique prête. Elle coûte de la faim, demande un temps de repos, et la maîtrise monte
  quand elle porte (jusqu'à deux fois plus forte).
- Seuls « Épée de lumière » et « Flux » viennent de l'œuvre ; les autres noms sont descriptifs.

### Roue de choix rapide
- Touche Z (maintenir) : huit cases de sorts ou de techniques ; on vise, on relâche.
- Rangée depuis le grimoire (bouton « Roue… ») ; gardée par monde, côté serveur.

### Cercles magiques
- Tracés avec la **craie magique** (`circle/`, `tools/circles.py`), dessinés en lumière par le client
  (`client/fx/CircleRenderer`) :
  - **amplification** : au centre, un sort est 1,5 fois plus fort et coûte 20 % de mana en moins ;
  - **scellement** : un sort lancé au centre y reste enfermé ; on touche le cercle pour le libérer, sans
    mana, à la puissance du lancer ;
  - **téléportation** : deux cercles reliés à la craie ; on se tient deux secondes au centre pour passer
    de l'un à l'autre (même entre deux mondes). À l'arrivée, il faut sortir du cercle pour repartir.
- Un cercle tombe si on retire son appui ; effacer un cercle défait le lien de son jumeau.

### Monstres de l'œuvre (`monster/`, `tools/monsters.py`)
- **Coyote Pax** : meutes de 4 à 8 ; frapper l'un d'eux ameute les autres.
- **Loup acide** (rang C) : crache de loin un jet qui brûle, empoisonne et ronge l'armure.
- **Tortue de roche géante** : frappée, elle rentre dans sa carapace (dégâts presque nuls) ; elle donne des
  cristaux de mana.
- **Hydre de manatite** (boss) : ses écailles absorbent la magie ; chaque grosse blessure tranche une de ses
  neuf têtes, qui repousse si le feu ne cautérise pas la plaie. Elle garde parfois les ruines anciennes.
- Ils apparaissent sur le continent démon (terres désolées, hauts plateaux, forêt, royaume).
- Les modèles sont générés comme ceux des personnages (`blockbench/monsters/`) et animés par le nom des os.

### Créatures de fantasy et camp gobelin (`monster/`, `world/GoblinCamp`, `tools/goblin_camp.py`)
- Pas de l'œuvre : des créatures de fantasy, modèles dans `tools/monsters.py` (bipèdes animés par
  `MonsterModel` : jambes, bras, arme sculptée dans le bras droit).
  - **Gobelin** (gourdin), **archer gobelin** (flèches), **chaman gobelin** (traits de feu qui n'enflamment
    que leur cible, soins des siens), **hobgobelin** (chef : cri de guerre, force et vitesse aux siens).
    Les gobelins ne se battent jamais entre eux et accourent quand on frappe l'un d'eux.
  - **Tréant** (forêts, la nuit) : paisible tant qu'on ne le frappe pas ; ses coups enracinent, le feu le
    blesse deux fois plus, il guérit au soleil.
  - **Ogre** (plaines, savanes, taïga, prairies, la nuit) : son tronc envoie voler sa cible.
- **Camp gobelin** (plaines, savanes, prairies) : palisade de pieux et crânes, tentes autour d'un feu, un
  coffre de butin, et la bande (gobelins, archers, chaman, hobgobelin). Un **totem** y appelle des
  renforts par petits groupes quand un joueur rôde, jusqu'à 8 gobelins ; l'abattre tarit le camp (il ne
  laisse rien). Pas d'apparition en paisible.
- La meute de coyotes n'alerte plus que les siens (avant, toutes les bêtes du mod répondaient).
- Guilde : gobelins au rang F, archers au rang E, hobgobelins au rang D, ogres et tréants au rang C.
- La fréquence des camps et des apparitions reste à régler après des essais en jeu.

### Apparence des races (`client/race/RaceLayer`, `tools/races.py`)
- La race choisie est visible de tous (attachement `race`) et ajoute des traits au skin du joueur : oreilles
  pointues de l'elfe (peintes avec la peau du skin), barbe du nain, oreilles et queue de l'homme-bête, tresses
  bleues du Migurd, joyau du Superd. L'humain garde son skin tel quel.

### Partager son savoir (`magic/Transcription`)
- Parchemin vierge : 3 papiers, une poche d'encre et un cristal de mana donnent 3 parchemins.
- Dans le grimoire, « Transcrire » écrit le sort montré sur un parchemin vierge. Il faut une maîtrise de 50
  et deux fois le coût du sort en mana. Le parchemin est signé de son auteur.
- Le lecteur apprend le sort s'il est à sa portée (mêmes prérequis que les parchemins trouvés) ; un sort
  inventé est ajouté à ses propres sorts créés. Progrès « Transmettre ».

### Quêtes racontées (`story/`)
- Un personnage propose sa quête quand on lui parle, la rappelle ensuite, et la reprend quand tout est
  fait. Proposer ou rappeler n'est qu'une réplique : il enseigne ou commerce toujours après. Seul le rendu
  d'une étape prend le clic.
- Étapes : abattre des créatures (les coups d'un compagnon recruté comptent), rapporter des objets, parler
  à quelqu'un, lancer un sort sans incantation. L'état est gardé à la mort.
- Sept quêtes tirées du roman :
  - **Paul** : *Le chevalier de Buena* (8 zombies), puis *Le labyrinthe de téléportation* (l'hydre de
    manatite, pour délivrer Zenith) ;
  - **Ghislaine** : *Les leçons de Ghislaine* (des livres pour apprendre à lire) ;
  - **Eris** : *Dead End* (coyotes pax et loups acides) ;
  - **Ruijerd** : *L'honneur des Superd* (brutes démoniaques, puis les Migurd) ;
  - **Roxy** : *Des nouvelles de Roxy* (prévenir les Migurd), après la boule d'eau ;
  - **Sylphie** : *Soigner sans parler* (Soin sans incantation), une fois Soin appris.
- Progrès « Une histoire à raconter » et « Le labyrinthe de téléportation » (21 étapes en tout). Le coup
  de grâce de l'hydre est porté au nom de son dernier assaillant.

### Progression et monde (passe de complétude)
- Objets enfin obtenables :
  - Aqua Heartia : récompense du rang A de la guilde, et rare dans les bibliothèques et les manoirs ;
  - bâton de guérisseuse : cadeau de fin d'apprentissage de Zenith ;
  - bâton de Roxy : vendu par les Migurd.
- **Progrès** (`tools/advancements.py`, `MkAdvancements`) : 19 étapes, de la naissance au rang de Saint,
  à la guilde, à l'escrime, aux cercles et au continent démon.
- **Lieux du continent démon** (`world/DemonStructures`), bâtis par le code :
  - villages Migurd (forêt et royaume) ;
  - château de Kishirika (royaume) ;
  - ruines anciennes avec un cercle actif (terres désolées, hauts plateaux).
  Les coffres ont leurs propres tables de butin.
- Sorts de rang Saint : **Flash Over** (feu), **Violent Storm** (vent). Et la **magie de perturbation**
  (barrière, Avancé), qui défait les sorts adverses autour du mage.
- **Aura de combat** (tōki) : l'épée à la main, force, vitesse, armure et vitesse d'attaque grandissent
  avec la maîtrise des techniques.

### La maîtrise hors des sorts (`magic/ElementalMovement`)
- **Pilier de terre** (touche `H`) : terre intermédiaire maîtrisée (50). Le pilier sort du sol sous le mage
  et le soulève, 4 blocs (6 à l'avancé, 8 au saint) ; coût 6 + 2 par bloc. Il tient 30 s puis s'enfonce bloc
  par bloc, du haut vers le bas : on redescend sans se blesser.
- **Chute amortie** : vent intermédiaire maîtrisé. Plus aucun dégât de chute, un coussin d'air à l'arrivée.
- **Vol** : vent avancé maîtrisé. Double saut pour s'envoler, comme en créatif ; 4 mana/s (8 en sprint), pas
  de régénération en vol. Sous 5 mana, le vent lâche le mage (la chute reste amortie) ; il ne reprend
  qu'à 15 % de la réserve. Le vol accordé est marqué sur le joueur (`WIND_FLIGHT`) pour être retiré à coup
  sûr, sans jamais toucher au créatif, au spectateur ni au vol d'un autre mod.
- Le joueur est prévenu une fois de chaque pouvoir débloqué.

### Créer un sort : le grimoire annoté (`client/screen/SpellCreatorScreen`)
- Les mots reconnus se colorent dans l'incantation même : invocation, école (dans sa couleur), forme,
  grandeur ; les mots écartés sont barrés (`IncantationParser.read` : chaque mot, sa place et son rôle).
- « Lecture des esprits » : une ligne par élément (invocation, école et ce qu'elle fait, forme, puissance,
  longueur, nom), tout ce qui manque à la fois, et la raison de chaque mot écarté (« venin » appelle la
  Détoxification, qui guérit du poison ; une forme nommée après une autre ; un bouclier d'attaque qui devient
  un mur…). Ce qui manque et ce qui est écarté passent en premier.
- La fiche du sort : badge DÉGÂTS / SOIN / PROTECTION / PURIFICATION / CONTRÔLE, le chiffre de base, la cible,
  le coût, la récitation, la recharge. Les chiffres viennent de `SpellStats`, que les effets utilisent aussi.
- « Ce qu'il faut savoir » : places, traités, rang de l'école (`SpellCreation`, la même vérification que le
  serveur).

### Combiner deux écoles, comme Rudeus (`magic/Fusion`)
- Un mot de fusion (« mêle », « unis », « fusion », *fuse*, *mix*…) lie la seconde école d'attaque nommée à la
  première : l'école la plus nommée garde la forme et les dégâts, l'autre ajoute son effet à chaque coup et
  marque le terrain à l'impact. Sans mot de fusion, rien ne change (la seconde école est écartée, avec un
  indice) : aucune incantation du roman n'en contient.
- Les six paires : eau + terre = Boue (englue, bourbier), eau + feu = Vapeur (ébouillante, aveugle), feu +
  terre = Magma (enflamme, sol en magma), feu + vent = Tempête de feu (brûle longtemps, projette), eau + vent
  = Foudre (un éclair par cible, comme Cumulonimbus), terre + vent = Tempête de sable (aveugle, repousse).
- Seules les formes qui frappent se combinent (boule, lance, pluie, explosion) ; un mur ou un bouclier garde
  une école. Une combinaison coûte une fois et demie le mana, et demande le traité et le rang du sort dans
  les deux écoles. Elle est gardée avec le sort (`CustomSpell.secondary`, absente des anciennes sauvegardes)
  et passe par les parchemins.
- À l'écran : les mots de fusion en violet, une ligne « Fusion » dans la lecture, la fiche aux deux couleurs.

### Donjons (`dungeon/`, Fantasy embarqué)
- **Portails anciens** : de rares ruines du monde (dalle usée, bornes brisées) gardent une pierre au cercle à demi
  effacé. La toucher ouvre une **instance** : une dimension créée pour l'occasion (Fantasy, embarquée dans le jar),
  bâtie aussitôt, effacée du serveur et du disque quand tout le monde en est sorti (ou une minute après le départ
  du dernier). Les joueurs à 8 blocs du portail entrent ensemble ; un autre portail ouvre un autre donjon. Le
  portail se recharge 5 minutes après la fermeture de son donjon.
- **Le labyrinthe** (`DungeonLayout`, pur calcul tiré d'une graine) : 9 salles closes, sans couloir, reliées par des
  cercles de téléportation, comme le labyrinthe de l'anime. Un arbre au hasard plus deux boucles qui égarent ; les
  trésors dans les culs-de-sac ; le gardien (une hydre de manatite) au plus profond, derrière un seul cercle.
- **Les salles** (`DungeonBuilder`) : de 19 à 37 blocs de large selon leur rôle, voûtées, piliers et lanternes
  d'âme, estrades des cercles. Chacune a une ou deux ambiances tirées au hasard : ruinée (gravats, toiles,
  ossements), envahie (mousse, racines, lianes lumineuses, fleurs de spores), cristalline (améthyste qui perce sol
  et murs), inondée (bassins sous des stalactites qui gouttent). L'antre du gardien est inondé et cristallin. La
  dimension a sa musique (abîmes), ses sons et ses cendres en suspens.
- Mourir au donjon : on en est rejeté au portail, sans rien perdre. Les murs ne se cassent pas, la craie ne
  relie pas ses cercles. Le gardien abattu (ou absent, en paisible) ouvre la sortie et son trésor.
- **Rangs** (`DungeonRank`), lus dans la couleur du portail : Débutant (vert, 7 salles, ogre), Intermédiaire
  (cyan, 9 salles, tréant), Avancé (violet, 11 salles, hydre), Saint (or, 13 salles, hydre). Plus haut : plus de
  boucles et de cercles piégés, des bêtes plus nombreuses et plus fortes (vie ×1 à ×2,6, dégâts à moitié), un
  gardien plus fort (l'ogre et le tréant, deux fois plus), des trésors plus riches (bâton de saint au rang Saint).
  Dans le monde, le rang suit la distance au centre (1500, 3500, 6000 blocs ; un sur six d'un rang au-dessus) ;
  une ruine sur quatre du continent démon garde un portail Avancé ou Saint.
- **Cercles piégés** : rien ne les distingue, mais ils ne mènent qu'à l'entrée, sans retour (un lien à sens unique).
  Ils sont dans les salles de combat profondes, jamais sur un passage. L'antre ressemble à son gardien : inondé et
  cristallin pour l'hydre, envahi de mousse pour le tréant, en ruine pour l'ogre.
- Plus tard : d'autres gardiens (des personnages du roman ?), des salles d'énigme.

### Moteur de mana (compat Create Fly, `compat/create`)
- Create Fly (le portage Fabric de Create) n'est pas requis : sans lui, le moteur n'existe pas (bloc, recette et
  tag sous condition). Avec lui, le **moteur de mana** a la forme et le réglage du moteur créatif (±256 tr/min).
- Accroupi + clic droit : le mage s'y lie et choisit l'école qui l'anime, parmi celles qu'il maîtrise. Du vent à
  la terre, de plus en plus fort (capacité 8, 16, 32, 64 par tr/min) et de plus en plus gourmand (×0,5 à ×1,5).
- Le coût suit la vitesse choisie : vitesse / 32 mana par seconde, fois l'école ; double si le mage est à plus de
  16 blocs ou dans une autre dimension (`machine/ManaMotorRules`). Sans mana, il cale ; il repart avec 15 de côté.
- La **réserve de mana** (cristal, sans Create) : on y verse son mana au clic droit (25 à la fois, 1000 au plus).
  Posée contre le moteur, elle prend le relais quand le mage est à court ou n'est pas en ligne.
- Les lunettes d'ingénieur montrent l'école, le mage, le coût et la source du mana.

### Interface
- Les textes du mod s'écrivent sans ombre (`client/Ui`).

### Tests
- Vérification en jeu : `./gradlew runClientGameTest`.
  - `SpellCreatorScreenTest` : captures de l'écran de création (mot écarté, soin, incantation incomplète,
    sort simple, combinaison suggérée, verrouillée puis permise) et bouton « Créer » actif seulement quand
    le serveur accepterait.
  - `DungeonTest` : entrer, passer un cercle, mourir (rejeté sans perte, instance effacée du serveur et du disque),
    recharge du portail, tour des salles, gardien abattu (sortie et trésor), donjon refermé joueur dedans, paisible.
  - `ManaMotorTest` (avec `-PmushokuCreate`) : moteur lié qui tourne et entraîne l'arbre, plus cher plus vite,
    double au loin, calé sans mana, relancé par une réserve, et le moteur d'un mage absent sur sa réserve.
  - `FusionCastTest` : une explosion d'eau mêlée de terre englue (l'eau seule non), une boule de terre mêlée
    de vent aveugle.
  - `ElementalMovementTest` : pilier refusé puis dressé, chute amortie par le vent (et pas avant), vol
    accordé, payé, retiré sans mana et rendu avec le mana, créatif intact.
  - `StructuresTest` : les trois lieux, les sorts de rang Saint, l'écran des progrès.
  - `FantasyMobsTest` : galerie, camp posé (bande, totem, coffre) et inscrit dans les plaines, renforts
    plafonnés, rien en paisible, archer et chaman sans tir fratricide ni incendie, tréant et feu.
  - `StoryQuestTest` : proposer sans bloquer le commerce, chasse, rendu, quête suivante, mort ; Roxy
    enseigne avec une quête en cours ; Migurd et livres de Ghislaine.
  - `BeastsTest` : les quatre monstres et leurs traits (meute, acide, carapace, têtes de l'hydre).
  - `RaceLooksTest` : la race transmise au client et l'apparence de chaque race.
  - `ScrollShareTest` : transcrire un sort (et un sort inventé) puis l'apprendre en lisant le parchemin.
  - `CircleTest` : suivi par le client, amplification, scellement, téléportation, lien défait.
  - `SwordWheelTest` : enseignement, techniques, Flux, roue rangée, tout gardé à la mort.
  - `TheoryTest` : la création de sort bloquée sans la théorie, puis acceptée.
  - `GuildTest` : l'inscription, puis une quête prise et rendue.
  - `AcademyTest` : écoles des villages, académie et professeurs, chaque sort dans la bibliothèque, tome
    relu sans se consumer, sort saint refusé, professeur de feu.
  - `DemonContinentTour` : une capture de chaque biome.
  - `CharacterScreenshots` prend des captures de chaque personnage (face, profil, dos) et des bâtons.
  - `CharacterFeatures` vérifie le commerce, l'œil, les familiers, la perturbation, la résurrection de
    Badigadi et le registre.
  - Captures : `build/run/clientGameTest/screenshots`.

## Ensuite

0. **Personnages, suite** :
   - ~~commerce~~, ~~apparition naturelle~~, ~~pouvoirs~~, ~~guilde~~ (faits) ;
   - ~~quêtes racontées par les personnages~~ (faites : sept quêtes ; d'autres à ajouter) ;
   - le continent démon : villages, et des structures (le château de Kishirika) ;
   - retouches des modèles dans Blockbench (Ruijerd et Eris faits ; le reste à revoir au besoin) ;
   - réglage des chances d'apparition après des essais en jeu.

1. ~~Déformation de l'air par la chaleur~~ (faite, `client/fx/HeatHaze`).
2. **Autres sorts de l'œuvre**, en vérifiant leurs noms et leurs rangs (le wiki fandom refuse les accès
   automatiques). Pistes :
   - ~~la magie de perturbation~~, ~~Flash Over~~, ~~Violent Storm~~ (faits) ;
   - un sort de terre de rang Saint (aucun nom sûr trouvé), Sandstorm (vent, Saint) ;
   - des sorts de barrière et de purification plus hauts ;
   - les rangs Roi et Empereur.
3. Essais en jeu et équilibrage : dégâts, coûts (Électrique se répète toutes les 6 ticks), croissance du
   mana, chances du muei.
4. **Modèles 3D Blockbench** : ~~bâtons~~, ~~cristal~~, ~~manuel~~ (faits, `tools/staves.py`, sources dans `blockbench/`).
   - Le serveur MCP Blockbench est déclaré dans `.mcp.json` (`http://localhost:3000/bb-mcp`).
   - Lancer Blockbench avec le plugin MCP avant la session.
5. Sons propres aux sorts : incantation, charge, impact. Ne jamais reprendre les sons ou assets de
   god-wand, qui sont sous « All Rights Reserved » ; seules les idées et le code MIT peuvent servir.
6. Gametests Fabric pour le lancer côté serveur.

## Après tout le reste (demandé)

- ~~Cercles magiques~~ et ~~cercles de téléportation~~ (faits). Pistes : cercle d'invocation, cercle de
  barrière, cercles dans les ruines du continent démon.
