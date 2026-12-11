package com.jobplatform.dto.response;

import java.util.List;

/**
 * A page read with a cursor. No total is returned on purpose: counting every open listing on each request is the cost this
 * paging avoids. Pass nextCursor back to get the following page.
 */
public record CursorPageResponse<T>(List<T> items, String nextCursor, boolean hasMore, int size) {
}
