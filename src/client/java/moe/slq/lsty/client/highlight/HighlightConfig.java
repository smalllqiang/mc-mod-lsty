package moe.slq.lsty.client.highlight;

import java.util.ArrayList;
import java.util.List;

/**
 * 持久化到 {@code config/lsty/highlights.json} 的根对象。
 */
public class HighlightConfig {
	public static final int CURRENT_VERSION = 1;

	public int version = CURRENT_VERSION;
	public List<HighlightQuery> queries = new ArrayList<>();
}
