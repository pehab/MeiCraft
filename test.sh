#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/test-classes
bash scripts/qr-dependency.sh
QR_JAR=build/dependencies/zxing-core-3.6.0.jar
java -m jdk.compiler/com.sun.tools.javac.Main -classpath "$QR_JAR" -d build/test-classes app/src/main/java/de/meiapps/meicraft/WorldTransfer.java app/src/main/java/de/meiapps/meicraft/QrCodec.java app/src/main/java/de/meiapps/meicraft/QrCameraFrame.java app/src/main/java/de/meiapps/meicraft/Furniture.java app/src/main/java/de/meiapps/meicraft/Garden.java app/src/main/java/de/meiapps/meicraft/Adventure.java app/src/main/java/de/meiapps/meicraft/Village.java app/src/main/java/de/meiapps/meicraft/Horizon.java app/src/main/java/de/meiapps/meicraft/Playground.java app/src/main/java/de/meiapps/meicraft/World.java app/src/main/java/de/meiapps/meicraft/Machines.java app/src/main/java/de/meiapps/meicraft/Railway.java app/src/main/java/de/meiapps/meicraft/Tracks.java app/src/main/java/de/meiapps/meicraft/Atlas.java app/src/main/java/de/meiapps/meicraft/Discovery.java app/src/main/java/de/meiapps/meicraft/Zoo.java app/src/main/java/de/meiapps/meicraft/Habitats.java app/src/main/java/de/meiapps/meicraft/Wildlife.java app/src/main/java/de/meiapps/meicraft/Pets.java app/src/main/java/de/meiapps/meicraft/Weather.java app/src/main/java/de/meiapps/meicraft/Boat.java app/src/main/java/de/meiapps/meicraft/Ships.java app/src/main/java/de/meiapps/meicraft/Rocket.java app/src/main/java/de/meiapps/meicraft/Moon.java tests/MoonTests.java tests/ShipTests.java tests/BoatTests.java tests/WildlifeTests.java tests/TrackTests.java app/src/main/java/de/meiapps/meicraft/Gondolas.java tests/MachineTests.java app/src/main/java/de/meiapps/meicraft/WorldArt.java tests/WorldArtTests.java app/src/main/java/de/meiapps/meicraft/Story.java app/src/main/java/de/meiapps/meicraft/Survival.java app/src/main/java/de/meiapps/meicraft/ResourceRetrofit.java app/src/main/java/de/meiapps/meicraft/ResourceClues.java app/src/main/java/de/meiapps/meicraft/Materials.java app/src/main/java/de/meiapps/meicraft/MaterialTerrain.java app/src/main/java/de/meiapps/meicraft/MaterialReactions.java app/src/main/java/de/meiapps/meicraft/Nature.java app/src/main/java/de/meiapps/meicraft/TreeGrowth.java app/src/main/java/de/meiapps/meicraft/Forge.java app/src/main/java/de/meiapps/meicraft/UpdateInfo.java app/src/main/java/de/meiapps/meicraft/SavedWorld.java app/src/main/java/de/meiapps/meicraft/OnlineWorld.java app/src/main/java/de/meiapps/meicraft/OnlineInventory.java app/src/main/java/de/meiapps/meicraft/OnlineTerrain.java app/src/main/java/de/meiapps/meicraft/OnlineSyncPolicy.java app/src/main/java/de/meiapps/meicraft/OnlineDiagnostics.java app/src/main/java/de/meiapps/meicraft/OnlineInventoryCipher.java app/src/main/java/de/meiapps/meicraft/OnlineChange.java app/src/main/java/de/meiapps/meicraft/OnlineRegionCache.java app/src/main/java/de/meiapps/meicraft/RealtimeStream.java app/src/main/java/de/meiapps/meicraft/OnlinePose.java app/src/main/java/de/meiapps/meicraft/OnlineJournal.java tests/MechanicsTests.java tests/MaterialBarTests.java app/src/main/java/de/meiapps/meicraft/Mechanics.java app/src/main/java/de/meiapps/meicraft/MaterialBar.java tests/JournalTests.java tests/RealtimeTests.java tests/OnlineRegionCacheTests.java tests/OnlineDeltaTests.java tests/OnlineInventoryCipherTests.java app/src/main/java/de/meiapps/meicraft/TerrainIndices.java app/src/main/java/de/meiapps/meicraft/ViewFrustum.java app/src/main/java/de/meiapps/meicraft/RenderMetrics.java app/src/main/java/de/meiapps/meicraft/VoxelMesher.java tests/ReferenceMesher.java tests/PerformanceContractTests.java tests/FrustumContractTests.java tests/OnlineSyncTests.java tests/OnlineTerrainTests.java tests/OnlineWorldTests.java tests/OnlineResourceTests.java tests/WorldTests.java tests/UpdateTests.java tests/StoryTests.java tests/SavedWorldTests.java tests/SurvivalTests.java tests/NatureTests.java tests/TreeGrowthTests.java tests/MaterialTests.java tests/ResourceTests.java tests/ForgeTests.java tests/WorldTransferTests.java tests/QrCameraFrameTests.java
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.WorldTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.UpdateTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.StoryTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.SavedWorldTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.SurvivalTests


java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.NatureTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.WorldTransferTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.QrCameraFrameTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.ForgeTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineWorldTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineResourceTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineTerrainTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineSyncTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.PerformanceContractTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.FrustumContractTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineRegionCacheTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineDeltaTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.OnlineInventoryCipherTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.RealtimeTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.JournalTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.TreeGrowthTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.MaterialTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.ResourceTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.MechanicsTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.MaterialBarTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.WorldArtTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.MachineTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.TrackTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.WildlifeTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.BoatTests
java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.ShipTests

java -cp "build/test-classes:$QR_JAR" de.meiapps.meicraft.MoonTests
