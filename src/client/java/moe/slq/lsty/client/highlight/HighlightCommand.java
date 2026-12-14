package moe.slq.lsty.client.highlight;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.stream.Stream;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * {@code /lsty highlight ...} 客户端命令。
 */
public final class HighlightCommand {
	private static final SuggestionProvider<FabricClientCommandSource> QUERY_NAMES =
			(context, builder) -> SharedSuggestionProvider.suggest(
					HighlightManager.getInstance().queries().stream().map(HighlightQuery::getName),
					builder
			);

	private static final SuggestionProvider<FabricClientCommandSource> BLOCK_IDS =
			(context, builder) -> SharedSuggestionProvider.suggest(
					BuiltInRegistries.BLOCK.keySet().stream()
							.filter(id -> !id.getPath().equals("air"))
							.map(Identifier::toString)
							.sorted(),
					builder
			);

	private static final SuggestionProvider<FabricClientCommandSource> ENTITY_IDS =
			(context, builder) -> SharedSuggestionProvider.suggest(
					BuiltInRegistries.ENTITY_TYPE.keySet().stream()
							.map(Identifier::toString)
							.sorted(),
					builder
			);

	private static final SuggestionProvider<FabricClientCommandSource> COLORS =
			(context, builder) -> SharedSuggestionProvider.suggest(
					Stream.of("#FFFFFF", "#FF5555", "#FF9A3C", "#FFD84A", "#62D96B", "#45D6D6", "#4C9AFF", "#A46BFF", "#FF6BD6"),
					builder
			);

	private HighlightCommand() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("lsty")
				.then(literal("highlight")
						.then(literal("open").executes(HighlightCommand::open))
						.then(literal("list").executes(HighlightCommand::list))
						.then(literal("add")
								.then(argument("name", StringArgumentType.string())
										.then(literal("block")
												.then(argument("id", IdentifierArgument.id())
														.suggests(BLOCK_IDS)
														.executes(HighlightCommand::addBlock)))
										.then(literal("entity")
												.then(argument("id", IdentifierArgument.id())
														.suggests(ENTITY_IDS)
														.executes(HighlightCommand::addEntity)))))
						.then(literal("remove")
								.then(argument("name", StringArgumentType.string())
										.suggests(QUERY_NAMES)
										.executes(HighlightCommand::remove)))
						.then(literal("enable")
								.then(argument("name", StringArgumentType.string())
										.suggests(QUERY_NAMES)
										.then(argument("enabled", BoolArgumentType.bool())
												.executes(HighlightCommand::enable))))
						.then(literal("target")
								.then(literal("add")
										.then(argument("name", StringArgumentType.string())
												.suggests(QUERY_NAMES)
												.then(literal("block")
														.then(argument("id", IdentifierArgument.id())
																.suggests(BLOCK_IDS)
																.executes(HighlightCommand::targetAddBlock)))
												.then(literal("entity")
														.then(argument("id", IdentifierArgument.id())
																.suggests(ENTITY_IDS)
																.executes(HighlightCommand::targetAddEntity)))))
								.then(literal("remove")
										.then(argument("name", StringArgumentType.string())
												.suggests(QUERY_NAMES)
												.then(literal("block")
														.then(argument("id", IdentifierArgument.id())
																.suggests(BLOCK_IDS)
																.executes(HighlightCommand::targetRemoveBlock)))
												.then(literal("entity")
														.then(argument("id", IdentifierArgument.id())
																.suggests(ENTITY_IDS)
																.executes(HighlightCommand::targetRemoveEntity))))))
						.then(literal("set")
								.then(argument("name", StringArgumentType.string())
										.suggests(QUERY_NAMES)
										.then(literal("max")
												.then(argument("value", IntegerArgumentType.integer(1, HighlightQuery.MAX_MAX_COUNT))
														.executes(HighlightCommand::setMax)))
										.then(literal("range")
												.then(argument("value", IntegerArgumentType.integer(0, HighlightQuery.MAX_RANGE_CHUNKS))
														.executes(HighlightCommand::setRange)))
										.then(literal("color")
												.then(argument("value", StringArgumentType.greedyString())
														.suggests(COLORS)
														.executes(HighlightCommand::setColor)))
										.then(literal("brightness")
												.then(argument("value", IntegerArgumentType.integer(0, 100))
														.executes(HighlightCommand::setBrightness)))))
						.then(literal("info")
								.then(argument("name", StringArgumentType.string())
										.suggests(QUERY_NAMES)
										.executes(HighlightCommand::info)))
						.then(literal("clear").executes(HighlightCommand::clear))
				)
		);
	}

	private static int open(CommandContext<FabricClientCommandSource> context) {
		HighlightManager.getInstance().openConfig(context.getSource().getClient());
		context.getSource().sendFeedback(Component.translatable("lsty.command.open"));
		return 1;
	}

	private static int list(CommandContext<FabricClientCommandSource> context) {
		HighlightManager manager = HighlightManager.getInstance();
		FabricClientCommandSource source = context.getSource();
		source.sendFeedback(Component.translatable("lsty.command.list.header", manager.queries().size()));

		for (HighlightQuery query : manager.queries()) {
			HighlightSnapshot snapshot = manager.snapshot(query);
			source.sendFeedback(Component.translatable(
					"lsty.command.list.entry",
					query.getName(),
					Component.translatable(query.isEnabled() ? "lsty.common.on" : "lsty.common.off"),
					query.blockIds().size(),
					query.entityIds().size(),
					snapshot.rangeChunks(),
					snapshot.highlightedCount(),
					query.maxCount()
			));
		}

		return manager.queries().size();
	}

	private static int addBlock(CommandContext<FabricClientCommandSource> context) {
		return add(context, true);
	}

	private static int addEntity(CommandContext<FabricClientCommandSource> context) {
		return add(context, false);
	}

	private static int add(CommandContext<FabricClientCommandSource> context, boolean block) {
		FabricClientCommandSource source = context.getSource();
		HighlightManager manager = HighlightManager.getInstance();
		String name = StringArgumentType.getString(context, "name").trim();
		Identifier id = context.getArgument("id", Identifier.class);

		if (name.isBlank()) {
			return fail(source, "lsty.command.error.name_empty");
		}
		if (!manager.canAddQuery()) {
			return fail(source, "lsty.command.error.too_many");
		}
		if (manager.find(name) != null) {
			return fail(source, "lsty.command.error.name_exists", name);
		}

		HighlightQuery query = new HighlightQuery(name);
		boolean added = block
				? query.addBlock(BuiltInRegistries.BLOCK.getValue(id))
				: query.addEntityType(BuiltInRegistries.ENTITY_TYPE.getValue(id));
		if (!added) {
			return fail(source, "lsty.command.error.bad_target", id.toString());
		}

		manager.addQuery(query);
		source.sendFeedback(Component.translatable("lsty.command.added", name, id.toString()));
		return 1;
	}

	private static int remove(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		String name = StringArgumentType.getString(context, "name");
		if (!HighlightManager.getInstance().removeQuery(name)) {
			return fail(source, "lsty.command.error.not_found", name);
		}

		source.sendFeedback(Component.translatable("lsty.command.removed", name));
		return 1;
	}

	private static int enable(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		HighlightQuery query = HighlightManager.getInstance().find(StringArgumentType.getString(context, "name"));
		if (query == null) {
			return fail(source, "lsty.command.error.not_found", StringArgumentType.getString(context, "name"));
		}

		boolean enabled = BoolArgumentType.getBool(context, "enabled");
		query.setEnabled(enabled);
		HighlightManager.getInstance().queryMutated(query);
		source.sendFeedback(Component.translatable(
				"lsty.command.enabled",
				query.getName(),
				Component.translatable(enabled ? "lsty.common.on" : "lsty.common.off")
		));
		return 1;
	}

	private static int targetAddBlock(CommandContext<FabricClientCommandSource> context) {
		return targetAdd(context, true);
	}

	private static int targetAddEntity(CommandContext<FabricClientCommandSource> context) {
		return targetAdd(context, false);
	}

	private static int targetAdd(CommandContext<FabricClientCommandSource> context, boolean block) {
		FabricClientCommandSource source = context.getSource();
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		Identifier id = context.getArgument("id", Identifier.class);
		boolean added = block
				? query.addBlock(BuiltInRegistries.BLOCK.getValue(id))
				: query.addEntityType(BuiltInRegistries.ENTITY_TYPE.getValue(id));
		if (!added) {
			return fail(source, "lsty.command.error.bad_target", id.toString());
		}

		HighlightManager.getInstance().queryMutated(query);
		source.sendFeedback(Component.translatable("lsty.command.target_added", query.getName(), id.toString()));
		return 1;
	}

	private static int targetRemoveBlock(CommandContext<FabricClientCommandSource> context) {
		return targetRemove(context, true);
	}

	private static int targetRemoveEntity(CommandContext<FabricClientCommandSource> context) {
		return targetRemove(context, false);
	}

	private static int targetRemove(CommandContext<FabricClientCommandSource> context, boolean block) {
		FabricClientCommandSource source = context.getSource();
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		Identifier id = context.getArgument("id", Identifier.class);
		boolean removed = block ? query.removeBlockId(id.toString()) : query.removeEntityId(id.toString());
		if (!removed) {
			return fail(source, "lsty.command.error.target_missing", id.toString());
		}

		HighlightManager.getInstance().queryMutated(query);
		source.sendFeedback(Component.translatable("lsty.command.target_removed", query.getName(), id.toString()));
		return 1;
	}

	private static int setMax(CommandContext<FabricClientCommandSource> context) {
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		query.setMaxCount(IntegerArgumentType.getInteger(context, "value"));
		HighlightManager.getInstance().queryMutated(query);
		context.getSource().sendFeedback(Component.translatable("lsty.command.max", query.getName(), query.maxCount()));
		return 1;
	}

	private static int setRange(CommandContext<FabricClientCommandSource> context) {
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		query.setRangeChunks(IntegerArgumentType.getInteger(context, "value"));
		HighlightManager.getInstance().queryMutated(query);
		context.getSource().sendFeedback(Component.translatable(
				"lsty.command.range",
				query.getName(),
				query.rangeChunks() == 0 ? Component.translatable("lsty.common.auto") : Component.literal(Integer.toString(query.rangeChunks()))
		));
		return 1;
	}

	private static int setColor(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		String raw = StringArgumentType.getString(context, "value");
		int color = HighlightColors.parseHex(raw);
		if (color < 0) {
			return fail(source, "lsty.command.error.bad_color", raw);
		}

		query.setColor(color);
		HighlightManager.getInstance().queryMutated(query);
		source.sendFeedback(Component.translatable("lsty.command.color", query.getName(), HighlightColors.toHex(query.color())));
		return 1;
	}

	private static int setBrightness(CommandContext<FabricClientCommandSource> context) {
		HighlightQuery query = requireQuery(context);
		if (query == null) {
			return 0;
		}

		query.setBrightness(IntegerArgumentType.getInteger(context, "value") / 100.0F);
		HighlightManager.getInstance().queryMutated(query);
		context.getSource().sendFeedback(Component.translatable("lsty.command.brightness", query.getName(), Math.round(query.brightness() * 100.0F)));
		return 1;
	}

	private static int info(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		String name = StringArgumentType.getString(context, "name");
		HighlightQuery query = HighlightManager.getInstance().find(name);
		if (query == null) {
			return fail(source, "lsty.command.error.not_found", name);
		}

		HighlightSnapshot snapshot = HighlightManager.getInstance().snapshot(query);
		source.sendFeedback(Component.translatable("lsty.command.info.header", query.getName()));
		source.sendFeedback(Component.translatable("lsty.command.info.enabled", Component.translatable(query.isEnabled() ? "lsty.common.on" : "lsty.common.off")));
		source.sendFeedback(Component.translatable("lsty.command.info.blocks", String.join(", ", query.blockIds())));
		source.sendFeedback(Component.translatable("lsty.command.info.entities", String.join(", ", query.entityIds())));
		source.sendFeedback(Component.translatable("lsty.command.info.max", query.maxCount()));
		source.sendFeedback(Component.translatable(
				"lsty.command.info.range",
				query.rangeChunks() == 0 ? Component.translatable("lsty.common.auto") : Component.literal(Integer.toString(query.rangeChunks())),
				snapshot.rangeChunks()
		));
		source.sendFeedback(Component.translatable("lsty.command.info.color", HighlightColors.toHex(query.color())));
		source.sendFeedback(Component.translatable("lsty.command.info.brightness", Math.round(query.brightness() * 100.0F)));
		source.sendFeedback(Component.translatable("lsty.command.info.current", snapshot.blocks().size(), snapshot.entities().size(), snapshot.highlightedCount()));
		return 1;
	}

	private static int clear(CommandContext<FabricClientCommandSource> context) {
		int count = HighlightManager.getInstance().queries().size();
		HighlightManager.getInstance().clearQueries();
		context.getSource().sendFeedback(Component.translatable("lsty.command.cleared", count));
		return count;
	}

	private static HighlightQuery requireQuery(CommandContext<FabricClientCommandSource> context) {
		String name = StringArgumentType.getString(context, "name");
		HighlightQuery query = HighlightManager.getInstance().find(name);
		if (query == null) {
			context.getSource().sendError(Component.translatable("lsty.command.error.not_found", name));
		}
		return query;
	}

	private static int fail(FabricClientCommandSource source, String key, Object... args) {
		source.sendError(Component.translatable(key, args));
		return 0;
	}
}
