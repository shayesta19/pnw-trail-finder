package com.shayesta.trailfinder.conditions;

/**
 * A closure or advisory from an agency feed.
 *
 * @param blocking whether this alert actually prevents the hike. A parking advisory is not a
 *                 closure, and treating every notice as blocking would empty the results list.
 */
public record Alert(
        String id,
        String title,
        String severity,
        boolean blocking,
        String source
) {
}
