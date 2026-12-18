package com.lovelyreader.ui

import org.junit.Assert.*
import org.junit.Test

class StarDiscoveryTest {
    @Test fun an_empty_query_is_not_a_match_for_every_item() {
        assertFalse(matchesBook("山海","旅人","  ",FieldKind.Both))
    }
    @Test fun local_search_obeys_the_same_title_and_author_scope_as_remote_search() {
        assertTrue(matchesBook("远山","旅人"," 远山 ",FieldKind.Title))
        assertFalse(matchesBook("远山","旅人","远山",FieldKind.Author))
        assertTrue(matchesBook("远山","旅人","旅",FieldKind.Author))
        assertFalse(matchesBook("远山","旅人","旅",FieldKind.Title))
        assertTrue(matchesBook("North","旅人","north",FieldKind.Both))
    }
}
