package com.nexolith.leftthegame.fake.job;

import java.util.function.BooleanSupplier;

/** Something they're busy with. The step runs every tick until it's false. The name is also a topic in chat.json, for when you ask */
public record Job(String name, BooleanSupplier step) {}
