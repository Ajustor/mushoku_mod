package com.ajustor.mushoku.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Ce qu'un sort fait dans la durée : une onde de choc qui s'étend, un orage qui frappe pendant dix
 * secondes. Chaque tâche est appelée une fois par tick avec son numéro de tick (0, 1, 2…).
 */
public final class MagicTasks {
	private static final List<Task> TASKS = new ArrayList<>();
	private static final List<Task> ADDED = new ArrayList<>();

	private MagicTasks() {
	}

	private static final class Task {
		final int duration;
		final IntConsumer step;
		final BooleanSupplier extend;
		final Runnable end;
		int tick;

		Task(int duration, IntConsumer step, BooleanSupplier extend, Runnable end) {
			this.duration = duration;
			this.step = step;
			this.extend = extend;
			this.end = end;
		}

		boolean finished() {
			return tick >= duration && !extend.getAsBoolean();
		}
	}

	/** Appelle {@code step} pendant {@code duration} ticks, en commençant au prochain tick. */
	public static void run(int duration, IntConsumer step) {
		ADDED.add(new Task(duration, step, () -> false, () -> {
		}));
	}

	/**
	 * Comme {@link #run}, mais la tâche dure au-delà de {@code duration} tant que {@code extend} est vrai
	 * (le mage maintient le sort) ; {@code end} est appelé une fois, au dernier tick.
	 */
	public static void sustain(int duration, BooleanSupplier extend, IntConsumer step, Runnable end) {
		ADDED.add(new Task(duration, step, extend, end));
	}

	/** Appelle {@code action} une fois, dans {@code delay} ticks. */
	public static void later(int delay, Runnable action) {
		run(delay + 1, tick -> {
			if (tick == delay) {
				action.run();
			}
		});
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			TASKS.addAll(ADDED);
			ADDED.clear();
			TASKS.removeIf(task -> {
				task.step.accept(task.tick++);
				if (task.finished()) {
					task.end.run();
					return true;
				}
				return false;
			});
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			TASKS.clear();
			ADDED.clear();
		});
	}
}
