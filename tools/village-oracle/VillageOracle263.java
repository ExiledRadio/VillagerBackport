import com.mojang.datafixers.util.Either;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.ListPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource;

/**
 * The villages and pillager outposts 26.3 lays out, by its own code, piece by piece.
 *
 * <pre>
 * VillageOracle263 out.txt hills n             each of the six structures at n (seed, chunk) pairs, on made-up ground
 *                                              (hills(x, z) below), the biome ignored: the layout alone
 * VillageOracle263 out.txt world seed radius   every village and outpost really starting within radius chunks of 0,0
 * </pre>
 *
 * Lines: {@code S structure seed chunkX chunkZ}, then for each piece in order
 * {@code P element rotation x y z minX minY minZ maxX maxY maxZ groundLevelDelta junctions}, a junction being
 * {@code sourceX,sourceGroundY,sourceZ}.
 * Run against 26.3's server jar and libraries; needs no server.
 */
public final class VillageOracle263 {
    static final String[] KINDS = {"village_plains", "village_desert", "village_savanna", "village_taiga", "village_snowy",
            "pillager_outpost"};

    record Loaded(RegistryAccess access, ResourceManager resources) {
    }

    /** The made-up ground: 1.12.2's self-test uses the same formula. */
    static int hills(int x, int z) {
        return 70 + Math.floorMod(x, 48) / 6 + Math.floorMod(z, 64) / 7 + (Math.floorMod(x * 7 + z * 13, 5) == 0 ? 1 : 0);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        PackRepository packs = ServerPacksSource.createVanillaTrustedRepository();
        Loaded loaded = Util.blockUntilDone(executor -> WorldLoader.load(
                new WorldLoader.InitConfig(new WorldLoader.PackConfig(packs, WorldDataConfiguration.DEFAULT, false, true),
                        Commands.CommandSelection.DEDICATED, PermissionSet.ALL_PERMISSIONS),
                context -> {
                    var dims = WorldPresets.createNormalWorldDimensions(context.datapackWorldRegistries())
                            .bake(context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
                    return new WorldLoader.DataLoadOutput<>(dims, dims.dimensionsRegistryAccess());
                },
                (resources, server, layers, dims) -> new Loaded(layers
                        .replaceFrom(net.minecraft.server.RegistryLayer.DIMENSIONS, dims.dimensionsRegistryAccess()).compositeAccess(), resources),
                Util.backgroundExecutor(), executor)).get();
        RegistryAccess access = loaded.access;
        Path tmp = Files.createTempDirectory("vo263");
        LevelStorageSource.LevelStorageAccess storage = LevelStorageSource.createDefault(tmp).createAccess("w");
        StructureTemplateManager templates = new StructureTemplateManager(loaded.resources, storage, DataFixers.getDataFixer(),
                access.lookupOrThrow(Registries.BLOCK));
        ChunkGenerator normal = WorldPresets.getNormalOverworld(access).generator();
        NoiseBasedChunkGenerator noise = (NoiseBasedChunkGenerator) normal;
        LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
        Registry<Structure> structures = access.lookupOrThrow(Registries.STRUCTURE);
        try (PrintWriter out = new PrintWriter(args[0], StandardCharsets.UTF_8)) {
            if (args[1].equals("hills")) {
                ChunkGenerator flat = new FlatLevelSource(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings.getDefault(
                        access.lookupOrThrow(Registries.BIOME), access.lookupOrThrow(Registries.STRUCTURE_SET),
                        access.lookupOrThrow(Registries.PLACED_FEATURE))) {
                    @Override
                    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor h, RandomState state) {
                        return hills(x, z);
                    }
                };
                RandomState state = RandomState.create(access.lookupOrThrow(Registries.NOISE), 0L, noise.generatorSettings().value());
                java.util.Random pick = new java.util.Random(263L);
                for (int i = 0; i < Integer.parseInt(args[2]); i++) {
                    long seed = i % 2 == 0 ? pick.nextLong() : pick.nextInt();
                    ChunkPos pos = new ChunkPos(pick.nextInt(4000) - 2000, pick.nextInt(4000) - 2000);
                    for (String kind : KINDS) {
                        Holder<Structure> s = structures.getOrThrow(key(kind));
                        dump(out, kind, seed, pos, start(s, access, flat, state, templates, seed, pos, height, b -> true));
                    }
                }
            } else {
                long seed = Long.parseLong(args[2]);
                int radius = Integer.parseInt(args[3]);
                RandomState state = RandomState.create(access.lookupOrThrow(Registries.NOISE), seed, noise.generatorSettings().value());
                ChunkGeneratorStructureState sets = normal.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), state, seed);
                for (String setName : new String[]{"villages", "pillager_outposts"}) {
                    StructureSet set = access.lookupOrThrow(Registries.STRUCTURE_SET)
                            .getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.withDefaultNamespace(setName))).value();
                    for (int x = -radius; x <= radius; x++) {
                        for (int z = -radius; z <= radius; z++) {
                            if (!set.placement().isStructureChunk(sets, x, z)) {
                                continue;
                            }
                            one(out, set, access, normal, state, templates, seed, new ChunkPos(x, z), height);
                        }
                    }
                }
            }
        }
        System.exit(0);
    }

    /** {@code ChunkGenerator.createStructures} for one set. */
    static void one(PrintWriter out, StructureSet set, RegistryAccess access, ChunkGenerator gen, RandomState state,
                    StructureTemplateManager templates, long seed, ChunkPos pos, LevelHeightAccessor height) {
        List<StructureSet.StructureSelectionEntry> options = new ArrayList<>(set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(seed, pos.x(), pos.z());
        int total = options.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!options.isEmpty()) {
            int index = 0;
            if (set.structures().size() > 1) {
                int choice = random.nextInt(total);
                for (StructureSet.StructureSelectionEntry option : options) {
                    choice -= option.weight();
                    if (choice < 0) {
                        break;
                    }
                    index++;
                }
            }
            StructureSet.StructureSelectionEntry picked = options.get(index);
            StructureStart start = start(picked.structure(), access, gen, state, templates, seed, pos, height,
                    picked.structure().value().biomes()::contains);
            if (start.isValid()) {
                dump(out, picked.structure().unwrapKey().get().identifier().getPath(), seed, pos, start);
                return;
            }
            options.remove(index);
            total -= picked.weight();
        }
    }

    static StructureStart start(Holder<Structure> s, RegistryAccess access, ChunkGenerator gen, RandomState state,
                                StructureTemplateManager templates, long seed, ChunkPos pos, LevelHeightAccessor height,
                                Predicate<Holder<Biome>> biome) {
        Climate.Sampler climate = state.createClimateSampler(SamplerContext.builder().enableCaches().build());
        return s.value().generate(s, Level.OVERWORLD, access, gen, gen.getBiomeSource(), climate, state, templates, seed, pos, 0,
                height, biome);
    }

    static ResourceKey<Structure> key(String name) {
        return ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace(name));
    }

    static void dump(PrintWriter out, String kind, long seed, ChunkPos pos, StructureStart start) {
        out.println("S " + kind + " " + seed + " " + pos.x() + " " + pos.z());
        for (StructurePiece p : start.getPieces()) {
            PoolElementStructurePiece piece = (PoolElementStructurePiece) p;
            BoundingBox b = piece.getBoundingBox();
            StringBuilder j = new StringBuilder();
            for (JigsawJunction k : piece.getJunctions()) {
                j.append(j.isEmpty() ? "" : ";").append(k.getSourceX()).append(',').append(k.getSourceGroundY()).append(',').append(k.getSourceZ());
            }
            out.println("P " + name(piece.getElement()) + " " + piece.getRotation().name() + " " + piece.getPosition().getX() + " "
                    + piece.getPosition().getY() + " " + piece.getPosition().getZ() + " " + b.minX() + " " + b.minY() + " " + b.minZ()
                    + " " + b.maxX() + " " + b.maxY() + " " + b.maxZ() + " " + piece.getGroundLevelDelta() + " " + j);
        }
    }

    static String name(StructurePoolElement e) {
        if (e instanceof SinglePoolElement s) {
            return s.getTemplateLocation().getPath();
        }
        if (e instanceof ListPoolElement l) {
            return "list:" + name(l.getElements().get(0));
        }
        return e instanceof FeaturePoolElement ? "feature" : "empty";
    }
}
