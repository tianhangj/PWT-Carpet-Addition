package pwt.carpet.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockEntityRemovedCacheTest {
	private interface FakeTicker {
		boolean isRemoved();
	}

	private static final FakeTicker NULL_TICKER = new FakeTicker() {
		@Override
		public boolean isRemoved() {
			return true;
		}
	};

	private static final class FakeBlockEntity implements BlockEntityRemovedCache.TrackedTarget {
		private boolean removed;
		private @Nullable Object removedWrapper;
		private int directIsRemovedCalls;

		private FakeBlockEntity(boolean initiallyRemoved) {
			this.removed = initiallyRemoved;
		}

		private FakeBlockEntity() {
			this(false);
		}

		private boolean isRemoved() {
			this.directIsRemovedCalls++;
			return this.removed;
		}

		private void setRemoved() {
			this.removed = true;
			BlockEntityRemovedCache.onTargetRemovedChanged(this, this.removed);
		}

		private void clearRemoved() {
			this.removed = false;
			BlockEntityRemovedCache.onTargetRemovedChanged(this, this.removed);
		}

		@Override
		public @Nullable Object pwt$getRemovedWrapper() {
			return this.removedWrapper;
		}

		@Override
		public void pwt$setRemovedWrapper(@Nullable Object wrapper) {
			this.removedWrapper = wrapper;
		}

		@Override
		public boolean pwt$isTargetRemoved() {
			return this.removed;
		}
	}

	private static final class FakeBoundTicker implements FakeTicker, BlockEntityRemovedCache.BoundTicker {
		private final FakeBlockEntity blockEntity;
		private final boolean cacheable;
		private int delegateIsRemovedCalls;

		private FakeBoundTicker(FakeBlockEntity blockEntity) {
			this(blockEntity, true);
		}

		private FakeBoundTicker(FakeBlockEntity blockEntity, boolean cacheable) {
			this.blockEntity = blockEntity;
			this.cacheable = cacheable;
		}

		@Override
		public boolean isRemoved() {
			this.delegateIsRemovedCalls++;
			return this.blockEntity.isRemoved();
		}

		@Override
		public @Nullable BlockEntityRemovedCache.TrackedTarget pwt$getCacheableTarget() {
			return this.cacheable ? this.blockEntity : null;
		}
	}

	private static final class CustomDynamicTicker implements FakeTicker {
		private boolean removed;
		private int calls;

		private CustomDynamicTicker(boolean initiallyRemoved) {
			this.removed = initiallyRemoved;
		}

		@Override
		public boolean isRemoved() {
			this.calls++;
			return this.removed;
		}
	}

	private static final class FakeWrapper implements BlockEntityRemovedCache.CachedWrapper {
		private @Nullable FakeTicker ticker;
		private byte removedState = BlockEntityRemovedCache.STATE_DYNAMIC;
		private final AtomicBoolean ruleEnabled;

		private FakeWrapper(@Nullable FakeTicker initialTicker, AtomicBoolean ruleEnabled) {
			this.ruleEnabled = ruleEnabled;
			this.ticker = initialTicker;
			BlockEntityRemovedCache.bind(this, this.ticker, NULL_TICKER);
		}

		private void rebind(@Nullable FakeTicker newTicker) {
			BlockEntityRemovedCache.unbind(this, this.ticker);
			this.ticker = newTicker;
			BlockEntityRemovedCache.bind(this, this.ticker, NULL_TICKER);
		}

		private boolean isRemoved() {
			if (this.ruleEnabled.get()) {
				byte state = this.removedState;
				if (state != BlockEntityRemovedCache.STATE_DYNAMIC) {
					return state == BlockEntityRemovedCache.STATE_TRUE_CACHED;
				}
			}
			return this.ticker.isRemoved();
		}

		@Override
		public byte pwt$getRemovedState() {
			return this.removedState;
		}

		@Override
		public void pwt$setRemovedState(byte state) {
			this.removedState = state;
		}
	}

	public static class BaseMethodHost {
		protected boolean remove;

		public boolean isRemoved() {
			return this.remove;
		}

		public void setRemoved() {
			this.remove = true;
		}

		public void clearRemoved() {
			this.remove = false;
		}
	}

	public static class InheritingSubclass extends BaseMethodHost {
	}

	public static class OverridingIsRemovedSubclass extends BaseMethodHost {
		@Override
		public boolean isRemoved() {
			return true;
		}
	}

	public static class DirectWriteSetRemovedSubclass extends BaseMethodHost {
		@Override
		public void setRemoved() {
			this.remove = true;
		}
	}

	public static class DirectWriteClearRemovedSubclass extends BaseMethodHost {
		@Override
		public void clearRemoved() {
			this.remove = false;
		}
	}

	public static class UntrustedModBlockEntity extends BlockEntity {
		public UntrustedModBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
			super(type, pos, state);
		}

		public void directWriteRemoved(boolean value) {
			this.remove = value;
		}
	}

	public static class DirectWriteModBlockEntity extends BlockEntity {
		public DirectWriteModBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
			super(type, pos, state);
		}

		@Override
		public void setRemoved() {
			this.remove = true;
		}

		@Override
		public void clearRemoved() {
			this.remove = false;
		}
	}

	@Test
	void nullTickerInitAndRebind() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeWrapper nullInitWrapper = new FakeWrapper(NULL_TICKER, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, nullInitWrapper.pwt$getRemovedState());
		assertTrue(nullInitWrapper.isRemoved());

		// Rebind live bound ticker -> NULL_TICKER detaches the BlockEntity back-link
		FakeBlockEntity be = new FakeBlockEntity();
		FakeBoundTicker bound = new FakeBoundTicker(be);
		FakeWrapper wrapper = new FakeWrapper(bound, enabled);
		assertSame(wrapper, be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(0, bound.delegateIsRemovedCalls);
		assertEquals(0, be.directIsRemovedCalls);

		wrapper.rebind(NULL_TICKER);
		assertNull(be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());

		// Subsequent mutations on the detached BlockEntity must not affect the NULL_TICKER wrapper
		be.clearRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());

		// Because the old wrapper detached cleanly, a new wrapper can bind and cache the same BlockEntity
		FakeWrapper secondWrapper = new FakeWrapper(new FakeBoundTicker(be), enabled);
		assertSame(secondWrapper, be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, secondWrapper.pwt$getRemovedState());
		assertFalse(secondWrapper.isRemoved());
	}

	@Test
	void boundBlockEntityLifecycleAndRebindBetweenEntities() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeBlockEntity oldBe = new FakeBlockEntity();
		FakeBoundTicker oldBound = new FakeBoundTicker(oldBe);
		FakeWrapper wrapper = new FakeWrapper(oldBound, enabled);

		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(0, oldBound.delegateIsRemovedCalls);

		oldBe.setRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());
		assertEquals(0, oldBound.delegateIsRemovedCalls);

		oldBe.clearRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(0, oldBound.delegateIsRemovedCalls);

		// Rebind to a new BlockEntity (already removed initially)
		FakeBlockEntity newBe = new FakeBlockEntity(true);
		FakeBoundTicker newBound = new FakeBoundTicker(newBe);
		wrapper.rebind(newBound);

		assertNull(oldBe.pwt$getRemovedWrapper());
		assertSame(wrapper, newBe.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());

		// Clear removed on newBe -> wrapper updates to false
		newBe.clearRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());

		// Mutating oldBe MUST NOT pollute the rebound wrapper
		oldBe.setRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());

		oldBe.clearRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());

		// Mutating newBe updates wrapper
		newBe.setRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());
		assertEquals(0, newBound.delegateIsRemovedCalls);
	}

	@Test
	void rebindSameBlockEntityKeepsCacheActive() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeBlockEntity be = new FakeBlockEntity();
		FakeBoundTicker firstBound = new FakeBoundTicker(be);
		FakeWrapper wrapper = new FakeWrapper(firstBound, enabled);

		assertSame(wrapper, be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());

		// LevelChunk.updateBlockEntityTicker frequently rebinds the same wrapper to a new BoundTickingBlockEntity
		// referencing the exact same BlockEntity (e.g. state updates on a ticking BE).
		FakeBoundTicker secondBound = new FakeBoundTicker(be);
		wrapper.rebind(secondBound);

		assertSame(wrapper, be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(0, secondBound.delegateIsRemovedCalls);

		be.setRemoved();
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());
		assertEquals(0, secondBound.delegateIsRemovedCalls);
	}

	@Test
	void multipleWrappersForSameBlockEntityDegradeSafely() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeBlockEntity sharedBe = new FakeBlockEntity();
		FakeBoundTicker bound1 = new FakeBoundTicker(sharedBe);
		FakeBoundTicker bound2 = new FakeBoundTicker(sharedBe);
		FakeBoundTicker bound3 = new FakeBoundTicker(sharedBe);

		FakeWrapper w1 = new FakeWrapper(bound1, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, w1.pwt$getRemovedState());
		assertSame(w1, sharedBe.pwt$getRemovedWrapper());

		// Second wrapper binds the same BlockEntity -> both degrade to STATE_DYNAMIC
		FakeWrapper w2 = new FakeWrapper(bound2, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, w1.pwt$getRemovedState());
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, w2.pwt$getRemovedState());
		assertSame(BlockEntityRemovedCache.MULTI_BOUND, sharedBe.pwt$getRemovedWrapper());

		// Third wrapper also immediately degrades to STATE_DYNAMIC
		FakeWrapper w3 = new FakeWrapper(bound3, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, w3.pwt$getRemovedState());

		// All three delegate dynamically and track setRemoved / clearRemoved accurately
		assertFalse(w1.isRemoved());
		assertFalse(w2.isRemoved());
		assertFalse(w3.isRemoved());
		assertEquals(1, bound1.delegateIsRemovedCalls);
		assertEquals(1, bound2.delegateIsRemovedCalls);
		assertEquals(1, bound3.delegateIsRemovedCalls);

		sharedBe.setRemoved();
		assertTrue(w1.isRemoved());
		assertTrue(w2.isRemoved());
		assertTrue(w3.isRemoved());

		sharedBe.clearRemoved();
		assertFalse(w1.isRemoved());
		assertFalse(w2.isRemoved());
		assertFalse(w3.isRemoved());

		// Rebinding w1 away to a clean BlockEntity restores caching on w1 without disturbing w2/w3
		FakeBlockEntity cleanBe = new FakeBlockEntity();
		FakeBoundTicker cleanBound = new FakeBoundTicker(cleanBe);
		w1.rebind(cleanBound);
		assertSame(BlockEntityRemovedCache.MULTI_BOUND, sharedBe.pwt$getRemovedWrapper());
		assertSame(w1, cleanBe.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, w1.pwt$getRemovedState());
		assertFalse(w1.isRemoved());
		assertEquals(0, cleanBound.delegateIsRemovedCalls);

		sharedBe.setRemoved();
		assertFalse(w1.isRemoved());
		assertTrue(w2.isRemoved());
		assertTrue(w3.isRemoved());
	}

	@Test
	void customThirdPartyTickerFallsBackDynamically() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		CustomDynamicTicker custom = new CustomDynamicTicker(false);

		FakeWrapper wrapper = new FakeWrapper(custom, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(1, custom.calls);

		custom.removed = true;
		assertTrue(wrapper.isRemoved());
		assertEquals(2, custom.calls);

		custom.removed = false;
		assertFalse(wrapper.isRemoved());
		assertEquals(3, custom.calls);

		// Rebinding from a cached BoundTicker to a custom ticker detaches old BE and degrades to dynamic
		FakeBlockEntity be = new FakeBlockEntity();
		wrapper.rebind(new FakeBoundTicker(be));
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());
		assertSame(wrapper, be.pwt$getRemovedWrapper());

		CustomDynamicTicker custom2 = new CustomDynamicTicker(true);
		wrapper.rebind(custom2);
		assertNull(be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, wrapper.pwt$getRemovedState());
		assertTrue(wrapper.isRemoved());
		custom2.removed = false;
		assertFalse(wrapper.isRemoved());
		assertEquals(2, custom2.calls);
	}

	@Test
	void uncacheableBoundTickerAndMethodOverrideDetection() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeBlockEntity clientOrCustomBe = new FakeBlockEntity();
		FakeBoundTicker uncacheable = new FakeBoundTicker(clientOrCustomBe, false);

		FakeWrapper wrapper = new FakeWrapper(uncacheable, enabled);
		assertNull(clientOrCustomBe.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, wrapper.pwt$getRemovedState());
		assertFalse(wrapper.isRemoved());
		assertEquals(1, uncacheable.delegateIsRemovedCalls);

		clientOrCustomBe.setRemoved();
		assertTrue(wrapper.isRemoved());
		assertEquals(2, uncacheable.delegateIsRemovedCalls);

		// Verify ClassValue helper checks trusted predicate AND all three lifecycle methods
		ClassValue<Boolean> trustedAllCache = BlockEntityRemovedCache.createSafeLifecycleCache(
			BaseMethodHost.class,
			type -> true,
			"isRemoved",
			"setRemoved",
			"clearRemoved"
		);
		assertTrue(trustedAllCache.get(BaseMethodHost.class));
		assertTrue(trustedAllCache.get(InheritingSubclass.class));
		assertFalse(trustedAllCache.get(OverridingIsRemovedSubclass.class));
		assertFalse(trustedAllCache.get(DirectWriteSetRemovedSubclass.class));
		assertFalse(trustedAllCache.get(DirectWriteClearRemovedSubclass.class));

		// Untrusted subclasses are rejected even when they inherit all three methods
		ClassValue<Boolean> trustedOnlyBase = BlockEntityRemovedCache.createSafeLifecycleCache(
			BaseMethodHost.class,
			type -> type == BaseMethodHost.class,
			"isRemoved",
			"setRemoved",
			"clearRemoved"
		);
		assertTrue(trustedOnlyBase.get(BaseMethodHost.class));
		assertFalse(trustedOnlyBase.get(InheritingSubclass.class));

		// Verify real Minecraft BlockEntity eligibility via BlockEntityRemovedSupport
		assertTrue(BlockEntityRemovedSupport.isSafelyCacheable(SignBlockEntity.class));
		assertFalse(BlockEntityRemovedSupport.isSafelyCacheable(BeaconBlockEntity.class));
		assertFalse(BlockEntityRemovedSupport.isSafelyCacheable(JukeboxBlockEntity.class));
		assertFalse(BlockEntityRemovedSupport.isSafelyCacheable(UntrustedModBlockEntity.class));
		assertFalse(BlockEntityRemovedSupport.isSafelyCacheable(DirectWriteModBlockEntity.class));
	}

	@Test
	void dynamicRuleToggleMaintainsConsistencyWithoutRebuild() {
		AtomicBoolean enabled = new AtomicBoolean(false);
		FakeBlockEntity be = new FakeBlockEntity();
		FakeBoundTicker bound = new FakeBoundTicker(be);
		FakeWrapper wrapper = new FakeWrapper(bound, enabled);

		// Rule disabled: delegates to underlying ticker, while cache still stays synchronized
		assertFalse(wrapper.isRemoved());
		assertEquals(1, bound.delegateIsRemovedCalls);

		be.setRemoved();
		assertTrue(wrapper.isRemoved());
		assertEquals(2, bound.delegateIsRemovedCalls);
		assertEquals(BlockEntityRemovedCache.STATE_TRUE_CACHED, wrapper.pwt$getRemovedState());

		// Enable rule dynamically: immediately serves from cache with zero delegation
		enabled.set(true);
		assertTrue(wrapper.isRemoved());
		assertEquals(2, bound.delegateIsRemovedCalls);

		be.clearRemoved();
		assertFalse(wrapper.isRemoved());
		assertEquals(2, bound.delegateIsRemovedCalls);

		// Disable again -> delegates normally
		enabled.set(false);
		assertFalse(wrapper.isRemoved());
		assertEquals(3, bound.delegateIsRemovedCalls);
	}

	@Test
	void nullTickerReferenceDegradesGracefullyWithoutNpeOnBindOrUnbind() {
		AtomicBoolean enabled = new AtomicBoolean(true);
		FakeWrapper wrapper = new FakeWrapper(null, enabled);
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, wrapper.pwt$getRemovedState());

		FakeBlockEntity be = new FakeBlockEntity();
		wrapper.rebind(new FakeBoundTicker(be));
		assertEquals(BlockEntityRemovedCache.STATE_FALSE_CACHED, wrapper.pwt$getRemovedState());

		wrapper.rebind(null);
		assertNull(be.pwt$getRemovedWrapper());
		assertEquals(BlockEntityRemovedCache.STATE_DYNAMIC, wrapper.pwt$getRemovedState());
	}

	@Test
	void randomizedParityAgainstDirectTickerIsRemoved() {
		Random rng = new Random(0x5057544245L);
		AtomicBoolean enabled = new AtomicBoolean(false);
		List<FakeBlockEntity> blockEntities = new ArrayList<>();
		List<CustomDynamicTicker> customTickers = new ArrayList<>();
		List<FakeWrapper> wrappers = new ArrayList<>();

		for (int i = 0; i < 16; i++) {
			blockEntities.add(new FakeBlockEntity(rng.nextBoolean()));
		}
		for (int i = 0; i < 6; i++) {
			customTickers.add(new CustomDynamicTicker(rng.nextBoolean()));
		}
		for (int i = 0; i < 20; i++) {
			wrappers.add(new FakeWrapper(randomTicker(rng, blockEntities, customTickers), enabled));
		}

		for (int step = 0; step < 5000; step++) {
			int op = rng.nextInt(100);
			if (op < 10) {
				enabled.set(!enabled.get());
			} else if (op < 35) {
				FakeBlockEntity be = blockEntities.get(rng.nextInt(blockEntities.size()));
				if (rng.nextBoolean()) {
					be.setRemoved();
				} else {
					be.clearRemoved();
				}
			} else if (op < 55) {
				CustomDynamicTicker ct = customTickers.get(rng.nextInt(customTickers.size()));
				ct.removed = rng.nextBoolean();
			} else if (op < 85) {
				FakeWrapper wrapper = wrappers.get(rng.nextInt(wrappers.size()));
				wrapper.rebind(randomTicker(rng, blockEntities, customTickers));
			} else {
				// Rebind one wrapper to a brand-new BlockEntity
				FakeBlockEntity fresh = new FakeBlockEntity(rng.nextBoolean());
				blockEntities.add(fresh);
				if (blockEntities.size() > 32) {
					blockEntities.remove(0);
				}
				wrappers.get(rng.nextInt(wrappers.size())).rebind(new FakeBoundTicker(fresh));
			}

			// Verify 100% parity for every wrapper against direct ticker.isRemoved()
			for (int i = 0; i < wrappers.size(); i++) {
				FakeWrapper wrapper = wrappers.get(i);
				boolean actual = wrapper.isRemoved();
				boolean expected = wrapper.ticker.isRemoved();
				assertEquals(expected, actual, "Mismatch at step=" + step + ", wrapper=" + i);
			}
		}
	}

	private static FakeTicker randomTicker(
		Random rng,
		List<FakeBlockEntity> blockEntities,
		List<CustomDynamicTicker> customTickers
	) {
		int kind = rng.nextInt(10);
		if (kind < 2) {
			return NULL_TICKER;
		}
		if (kind < 7) {
			return new FakeBoundTicker(blockEntities.get(rng.nextInt(blockEntities.size())), true);
		}
		if (kind < 8) {
			return new FakeBoundTicker(blockEntities.get(rng.nextInt(blockEntities.size())), false);
		}
		return customTickers.get(rng.nextInt(customTickers.size()));
	}
}
