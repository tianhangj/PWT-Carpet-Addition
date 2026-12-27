package pwt.carpet.util;

import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Three-state local {@code removed} cache and single-wrapper back-link state machine for
 * {@code LevelChunk$RebindableTickingBlockEntityWrapper}.
 *
 * <p>Decoupled from Minecraft runtime classes so every lifecycle transition (initialization,
 * rebinding, {@code setRemoved}/{@code clearRemoved} propagation, multi-wrapper degradation,
 * and third-party ticker fallback) can be tested directly in standalone JUnit 5 tests.
 */
public final class BlockEntityRemovedCache {
	/** Definitely not removed ({@code isRemoved() == false}). */
	public static final byte STATE_FALSE_CACHED = 0;

	/** Definitely removed ({@code isRemoved() == true}). */
	public static final byte STATE_TRUE_CACHED = 1;

	/** Cannot safely cache; delegate to {@code ticker.isRemoved()}. */
	public static final byte STATE_DYNAMIC = 2;

	/**
	 * Sentinel stored on a {@link TrackedTarget} once multiple distinct wrappers have bound to it
	 * concurrently. Any subsequent bind to that target immediately degrades to {@link #STATE_DYNAMIC}.
	 */
	public static final Object MULTI_BOUND = new Object();

	/**
	 * Duck interface implemented by {@code LevelChunk$RebindableTickingBlockEntityWrapper}.
	 */
	public interface CachedWrapper {
		byte pwt$getRemovedState();

		void pwt$setRemovedState(byte state);
	}

	/**
	 * Duck interface implemented by {@code BlockEntity}.
	 */
	public interface TrackedTarget {
		@Nullable
		Object pwt$getRemovedWrapper();

		void pwt$setRemovedWrapper(@Nullable Object wrapper);

		boolean pwt$isTargetRemoved();
	}

	/**
	 * Duck interface implemented by {@code LevelChunk$BoundTickingBlockEntity}.
	 * Returns {@code null} when the underlying {@code BlockEntity} cannot be safely cached
	 * (for example, client-side levels or subclasses overriding {@code BlockEntity.isRemoved()}).
	 */
	public interface BoundTicker {
		@Nullable
		TrackedTarget pwt$getCacheableTarget();
	}

	private BlockEntityRemovedCache() {
	}

	public static byte stateForRemoved(boolean removed) {
		return removed ? STATE_TRUE_CACHED : STATE_FALSE_CACHED;
	}

	/**
	 * Creates a thread-safe {@link ClassValue} cache checking whether a class is eligible for
	 * local {@code removed}-state caching:
	 * <ol>
	 *     <li>It must be assignable to {@code baseClass} and pass {@code trustedClassPredicate}
	 *     (preventing untrusted third-party subclasses from directly mutating protected
	 *     {@code BlockEntity.remove} outside {@code setRemoved()}/{@code clearRemoved()}).</li>
	 *     <li>Every no-arg lifecycle method in {@code requiredUnoverriddenMethods} must be
	 *     inherited directly from {@code baseClass} without overriding.</li>
	 * </ol>
	 */
	public static ClassValue<Boolean> createSafeLifecycleCache(
		Class<?> baseClass,
		Predicate<Class<?>> trustedClassPredicate,
		String... requiredUnoverriddenMethods
	) {
		String[] methods = requiredUnoverriddenMethods.clone();
		return new ClassValue<>() {
			@Override
			protected Boolean computeValue(Class<?> type) {
				if (type == null || !baseClass.isAssignableFrom(type) || !trustedClassPredicate.test(type)) {
					return Boolean.FALSE;
				}
				for (String methodName : methods) {
					try {
						if (type.getMethod(methodName).getDeclaringClass() != baseClass) {
							return Boolean.FALSE;
						}
					} catch (NoSuchMethodException e) {
						return Boolean.FALSE;
					}
				}
				return Boolean.TRUE;
			}
		};
	}

	/**
	 * Unbinds {@code wrapper} from {@code oldTicker}'s target back-link if {@code oldTicker}
	 * is a cacheable {@link BoundTicker} whose target still points to {@code wrapper}, and resets
	 * {@code wrapper}'s cached state to {@link #STATE_DYNAMIC}.
	 */
	public static void unbind(CachedWrapper wrapper, @Nullable Object oldTicker) {
		if (oldTicker instanceof BoundTicker bound) {
			TrackedTarget target = bound.pwt$getCacheableTarget();
			if (target != null && target.pwt$getRemovedWrapper() == wrapper) {
				target.pwt$setRemovedWrapper(null);
			}
		}
		wrapper.pwt$setRemovedState(STATE_DYNAMIC);
	}

	/**
	 * Binds {@code wrapper} to {@code newTicker} and computes its cached {@code removed} state.
	 *
	 * @param wrapper    the rebindable wrapper being initialized or rebound
	 * @param newTicker  the new underlying ticker
	 * @param nullTicker the {@code LevelChunk.NULL_TICKER} sentinel (always removed)
	 */
	public static void bind(CachedWrapper wrapper, @Nullable Object newTicker, Object nullTicker) {
		if (newTicker == nullTicker) {
			wrapper.pwt$setRemovedState(STATE_TRUE_CACHED);
			return;
		}
		if (newTicker instanceof BoundTicker bound) {
			TrackedTarget target = bound.pwt$getCacheableTarget();
			if (target != null) {
				Object existing = target.pwt$getRemovedWrapper();
				if (existing == null || existing == wrapper) {
					target.pwt$setRemovedWrapper(wrapper);
					wrapper.pwt$setRemovedState(stateForRemoved(target.pwt$isTargetRemoved()));
					return;
				}
				if (existing instanceof CachedWrapper otherWrapper) {
					otherWrapper.pwt$setRemovedState(STATE_DYNAMIC);
				}
				target.pwt$setRemovedWrapper(MULTI_BOUND);
			}
		}
		wrapper.pwt$setRemovedState(STATE_DYNAMIC);
	}

	/**
	 * Unbinds {@code oldTicker} and binds {@code newTicker} for {@code wrapper}.
	 */
	public static void rebind(
		CachedWrapper wrapper,
		@Nullable Object oldTicker,
		@Nullable Object newTicker,
		Object nullTicker
	) {
		unbind(wrapper, oldTicker);
		bind(wrapper, newTicker, nullTicker);
	}

	/**
	 * Propagates a change to {@code target}'s {@code remove} flag into its single bound wrapper,
	 * if one is attached.
	 */
	public static void onTargetRemovedChanged(TrackedTarget target, boolean removed) {
		Object wrapper = target.pwt$getRemovedWrapper();
		if (wrapper instanceof CachedWrapper cachedWrapper) {
			cachedWrapper.pwt$setRemovedState(stateForRemoved(removed));
		}
	}
}
