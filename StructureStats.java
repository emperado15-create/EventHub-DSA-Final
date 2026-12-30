package eventhub.service;

/**
 * Read-only snapshot of the internal state of the custom data structures,
 * shown in the GUI's data-structure monitor and used by benchmarks.
 */
public record StructureStats(
        int eventArraySize, int eventArrayCapacity, int eventArrayResizes,
        int eventHashSize, int eventHashBuckets, double eventHashLoadFactor, int eventHashRehashes,
        int eventHashMaxChain,
        int treeSize, int treeHeight,
        int trieNodes, int trieWords, int trieEntries,
        int reservationRecords, int activeKeys, int activeHashBuckets, double activeHashLoadFactor,
        int activeHashRehashes, int actionStackSize, int studentCount) { }
