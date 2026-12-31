/*
 * Copyright (C) 2026 MarbleGate
 * SPDX-License-Identifier: LGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package dev.marblegate.letemburn.gametest;

import static dev.ryanhcode.sable.neoforge.gametest.SableTestHelper.absolutePosition;
import static dev.ryanhcode.sable.neoforge.gametest.SableTestHelper.spawnSingleBlockSubLevel;

import ballistix.api.event.BlastEvent;
import ballistix.common.blast.tier3.BlastAntimatter;
import ballistix.common.blast.tier3.BlastDarkmatter;
import ballistix.common.blast.tier3.BlastLargeAntimatter;
import ballistix.common.blast.tier3.BlastNuclear;
import ballistix.common.blast.util.Blast;
import ballistix.common.block.subtype.SubtypeBlast;
import ballistix.common.settings.BallistixConfig;
import ballistix.registers.BallistixBlocks;
import dev.marblegate.letemburn.LetEmBurn;
import dev.marblegate.letemburn.common.impulse.ExplosionImpulseBridge.ApplicationResult;
import dev.marblegate.letemburn.common.impulse.ExplosionImpulseProfile;
import dev.marblegate.letemburn.common.impulse.ExplosionImpulseProfile.Direction;
import dev.marblegate.letemburn.gametest.audit.BallistixImpactAudit;
import dev.marblegate.letemburn.integration.ballistix.BallistixCompatibilityHooks;
import dev.marblegate.letemburn.integration.ballistix.BallistixImpulseProfiles;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.joml.Vector3d;
import voltaic.api.radiation.RadiationSystem;

@PrefixGameTestTemplate(false)
public final class BallistixPayloadGameTests {
    private BallistixPayloadGameTests() {}

    @GameTest(templateNamespace = LetEmBurn.MOD_ID, template = "bootstrap", timeoutTicks = 20)
    public static void nativeBlastProfilesMatchTheirImpulseAndRadius(GameTestHelper helper) {
        if (BallistixImpulseProfiles.explicitProfileCount() != SubtypeBlast.values().length) {
            helper.fail("Ballistix impulse profiles no longer match the native blast IDs");
        }
        for (SubtypeBlast type : SubtypeBlast.values()) {
            ExplosionImpulseProfile profile = BallistixImpulseProfiles.resolve(type);
            Direction expected = switch (type) {
                case attractive, darkmatter -> Direction.INWARD;
                case antigravity -> Direction.UPWARD;
                case incendiary, shrapnel, chemical, anvil, infestive, debilitation, fragmentation, contagious, emp, rejuvination, landmine -> Direction.NONE;
                default -> Direction.OUTWARD;
            };
            if (profile == null || profile.direction() != expected) {
                helper.fail("Missing or incorrect impulse profile for " + type.id());
            }
        }

        BallistixConfig config = BallistixConfig.INSTANCE;
        double sonic = config.EXPLOSIVE_SONIC_RADIUS.getAsDouble();
        boolean independentRadii = ModList.get().getModContainerById("ballistix").orElseThrow()
                .getModInfo().getVersion().compareTo(new DefaultArtifactVersion("1.0.14")) >= 0;
        assertPulseRadius(helper, SubtypeBlast.sonic, sonic);
        assertPulseRadius(helper, SubtypeBlast.endothermic,
                independentRadii ? config.EXPLOSIVE_ENDOTHERMIC_RADIUS.getAsDouble() : sonic);
        assertPulseRadius(helper, SubtypeBlast.exothermic,
                independentRadii ? config.EXPLOSIVE_EXOTHERMIC_RADIUS.getAsDouble() : sonic);
        assertPulseRadius(helper, SubtypeBlast.hypersonic,
                independentRadii ? config.EXPLOSIVE_HYPERSONIC_RADIUS.getAsDouble() : sonic);
        helper.succeed();
    }

    private static void assertPulseRadius(GameTestHelper helper, SubtypeBlast type, double configuredRadius) {
        ExplosionImpulseProfile profile = BallistixImpulseProfiles.resolve(type);
        if (profile == null || profile.radius() != 2.0D * configuredRadius) {
            helper.fail("Unexpected impulse radius for " + type.id() + ": " + profile);
        }
    }

    @GameTest(templateNamespace = LetEmBurn.MOD_ID, template = "bootstrap", timeoutTicks = 120)
    public static void directCondensiveImpactUsesNativeBlast(GameTestHelper helper) {
        ServerSubLevelContainer container = LetEmBurnGameTests.requireContainer(helper);
        SubLevelPhysicsSystem physicsSystem = LetEmBurnGameTests.requirePhysics(container);
        LetEmBurnGameTests.addWall(helper, 3);
        BallistixImpactAudit.clearWithin(helper.getBounds());
        BlockState payload = BallistixBlocks.BLOCKS_EXPLOSIVE
                .getValue(SubtypeBlast.condensive)
                .defaultBlockState();
        ServerSubLevel subLevel = spawnSingleBlockSubLevel(
                container,
                absolutePosition(helper, new Vector3d(2.5D, 4.0D, 1.5D)),
                payload);
        RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
        LetEmBurnGameTests.launch(helper, handle, new Vector3d(0.0D, 100.0D, 20.0D));

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    if (BallistixImpactAudit.impactsWithin(helper.getBounds()) != 1) {
                        helper.fail("Direct Ballistix payload did not perform exactly one native blast");
                    }
                    if (BallistixImpactAudit.bridgeStartsWithin(helper.getBounds()) != 1) {
                        helper.fail("Direct Ballistix payload did not enter the Sable bridge exactly once");
                    }
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = LetEmBurn.MOD_ID, template = "bootstrap", timeoutTicks = 60)
    public static void nativeBlastIdentityIsDeduplicatedPerTick(GameTestHelper helper) {
        ServerSubLevelContainer container = LetEmBurnGameTests.requireContainer(helper);
        SubLevelPhysicsSystem physicsSystem = LetEmBurnGameTests.requirePhysics(container);
        ServerSubLevel subLevel = spawnSingleBlockSubLevel(
                container,
                absolutePosition(helper, new Vector3d(5.5D, 3.0D, 5.5D)),
                Blocks.IRON_BLOCK.defaultBlockState());
        RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
        AtomicReference<ApplicationResult> firstResult = new AtomicReference<>();
        AtomicReference<Vector3d> immediateLinearVelocity = new AtomicReference<>();
        AtomicReference<Vector3d> immediateAngularVelocity = new AtomicReference<>();
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    Blast blast = SubtypeBlast.repulsive.createBlast(
                            helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), null, null);
                    ApplicationResult first = BallistixCompatibilityHooks.onNativeBlastStarted(blast);
                    ApplicationResult second = BallistixCompatibilityHooks.onNativeBlastStarted(blast);
                    if (first.deduplicated() || first.affectedBodies() != 1 || !second.deduplicated()) {
                        helper.fail("Blast identity/game-tick deduplication failed");
                    }
                    firstResult.set(first);
                    immediateLinearVelocity.set(handle.getLinearVelocity(new Vector3d()));
                    immediateAngularVelocity.set(handle.getAngularVelocity(new Vector3d()));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    Vector3d linearVelocity = handle.getLinearVelocity(new Vector3d());
                    Vector3d angularVelocity = handle.getAngularVelocity(new Vector3d());
                    if (linearVelocity.x * linearVelocity.x + linearVelocity.z * linearVelocity.z <= 1.0E-12D) {
                        helper.fail(("Native Ballistix blast did not displace the Sable structure; "
                                + "immediateLinear=%s, delayedLinear=%s, immediateAngular=%s, "
                                + "delayedAngular=%s, mass=%s, bounds=%s, pose=%s, result=%s")
                                        .formatted(
                                                immediateLinearVelocity.get(),
                                                linearVelocity,
                                                immediateAngularVelocity.get(),
                                                angularVelocity,
                                                subLevel.getMassTracker().getMass(),
                                                subLevel.getPlot().getBoundingBox(),
                                                subLevel.logicalPose(),
                                                firstResult.get()));
                    }
                    if (angularVelocity.lengthSquared() <= 1.0E-12D) {
                        helper.fail("Off-centre Ballistix impulse did not produce Sable torque");
                    }
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = LetEmBurn.MOD_ID, template = "bootstrap", timeoutTicks = 120)
    public static void cancelledNativeBlastRestoresProjectedPayload(GameTestHelper helper) {
        ServerSubLevelContainer container = LetEmBurnGameTests.requireContainer(helper);
        SubLevelPhysicsSystem physicsSystem = LetEmBurnGameTests.requirePhysics(container);
        LetEmBurnGameTests.addWall(helper, 3);
        BallistixImpactAudit.clearWithin(helper.getBounds());
        BlockState payload = BallistixBlocks.BLOCKS_EXPLOSIVE
                .getValue(SubtypeBlast.condensive)
                .defaultBlockState();
        ServerSubLevel subLevel = spawnSingleBlockSubLevel(
                container,
                absolutePosition(helper, new Vector3d(2.5D, 4.0D, 1.5D)),
                payload);
        RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
        AtomicInteger cancellations = new AtomicInteger();
        var listener = new java.util.function.Consumer<BlastEvent.ConstructBlastEvent>() {
            @Override
            public void accept(BlastEvent.ConstructBlastEvent event) {
                if (event.iExplosion.getBlastType() == SubtypeBlast.condensive
                        && helper.getBounds().inflate(2.0D).contains(event.iExplosion.position.getCenter())
                        && cancellations.getAndIncrement() == 0) {
                    event.setCanceled(true);
                    Vector3d stoppingImpulse = handle.getLinearVelocity(new Vector3d())
                            .negate()
                            .mul(subLevel.getMassTracker().getMass());
                    handle.applyLinearImpulse(stoppingImpulse);
                }
            }
        };
        NeoForge.EVENT_BUS.addListener(listener);
        LetEmBurnGameTests.launch(helper, handle, new Vector3d(0.0D, 100.0D, 20.0D));

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> NeoForge.EVENT_BUS.unregister(listener))
                .thenExecute(() -> {
                    BlockPos payloadPosition = subLevel.getPlot().getCenterBlock();
                    if (cancellations.get() < 1) {
                        helper.fail("Projected Ballistix blast did not reach the cancellable native event");
                    }
                    if (!subLevel.getLevel().getBlockState(payloadPosition).equals(payload)) {
                        helper.fail("Cancelled Ballistix blast did not restore its projected payload");
                    }
                    if (BallistixImpactAudit.impactsWithin(helper.getBounds()) != 0
                            || BallistixImpactAudit.bridgeStartsWithin(helper.getBounds()) != 0) {
                        helper.fail("Cancelled Ballistix blast was incorrectly recorded as started");
                    }
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = LetEmBurn.MOD_ID, template = "bootstrap", timeoutTicks = 40)
    public static void destructiveTierThreeBlastsAreConstructOnly(GameTestHelper helper) {
        BlockPos position = helper.absolutePos(new BlockPos(1, 2, 1));
        int radiationSourcesBefore = RadiationSystem.getRadiationSources(helper.getLevel()).size();
        Blast nuclear = SubtypeBlast.nuclear.createBlast(helper.getLevel(), position, null, null);
        Blast antimatter = SubtypeBlast.antimatter.createBlast(helper.getLevel(), position, null, null);
        Blast largeAntimatter = SubtypeBlast.largeantimatter.createBlast(helper.getLevel(), position, null, null);
        Blast darkmatter = SubtypeBlast.darkmatter.createBlast(helper.getLevel(), position, null, null);
        if (!(nuclear instanceof BlastNuclear)
                || !(antimatter instanceof BlastAntimatter)
                || !(largeAntimatter instanceof BlastLargeAntimatter)
                || !(darkmatter instanceof BlastDarkmatter)) {
            helper.fail("High-cost blast factory mapping changed");
        }

        AtomicInteger constructEvents = new AtomicInteger();
        var listener = new java.util.function.Consumer<BlastEvent.ConstructBlastEvent>() {
            @Override
            public void accept(BlastEvent.ConstructBlastEvent event) {
                if (event.iExplosion == nuclear) {
                    constructEvents.incrementAndGet();
                }
            }
        };
        NeoForge.EVENT_BUS.addListener(listener);
        NeoForge.EVENT_BUS.post(new BlastEvent.ConstructBlastEvent(helper.getLevel(), nuclear));
        NeoForge.EVENT_BUS.unregister(listener);
        if (constructEvents.get() != 1) {
            helper.fail("Ballistix construct event ownership changed");
        }
        if (RadiationSystem.getRadiationSources(helper.getLevel()).size() != radiationSourcesBefore) {
            helper.fail("Construct-only compatibility check created a second radiation source");
        }

        ExplosionImpulseProfile nuclearProfile = BallistixImpulseProfiles.resolve(SubtypeBlast.nuclear);
        double expectedEntityRadius = 4.0D
                * BallistixConfig.INSTANCE.EXPLOSIVE_NUCLEAR_SIZE.getAsDouble();
        if (nuclearProfile == null
                || Double.compare(nuclearProfile.radius(), expectedEntityRadius) != 0) {
            helper.fail("Nuclear impulse profile was not constructible");
        }
        ResourceLocation type = nuclear.getBlastType().id();
        if (!type.equals(SubtypeBlast.nuclear.id())) {
            helper.fail("Nuclear blast type identity changed");
        }
        // No performExplosion(), preExplode(), explode(), or postExplode() call is permitted here.
        helper.succeed();
    }
}
