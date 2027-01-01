package ca.pkay.rcloneexplorer.Activities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;

/**
 * What another app shares is looked at entry by entry. The tests use
 * strings in the place of addresses.
 */
public class SharingActivityTest {

    @Test
    public void valueOfTheRightTypeIsKept() {
        assertEquals("a", SharingActivity.ofType(String.class, "a"));
    }

    @Test
    public void valueOfAnotherTypeBecomesNull() {
        assertNull(SharingActivity.ofType(String.class, 1));
        assertNull(SharingActivity.ofType(String.class, new ArrayList<>(Collections.singletonList("a"))));
        assertNull(SharingActivity.ofType(String.class, null));
    }

    @Test
    public void listKeepsItsEntriesInOrder() {
        assertEquals(Arrays.asList("a", "b"),
                SharingActivity.listOfType(String.class, new ArrayList<>(Arrays.asList("a", "b"))));
    }

    @Test
    public void entryOfAnotherTypeBecomesNull() {
        assertEquals(Arrays.asList("a", null, null, "b"),
                SharingActivity.listOfType(String.class, new ArrayList<>(Arrays.asList("a", 1, null, "b"))));
    }

    @Test
    public void emptyListStaysEmpty() {
        assertEquals(Collections.emptyList(),
                SharingActivity.listOfType(String.class, new ArrayList<>()));
    }

    @Test
    public void whatIsNoListGivesOneNullEntry() {
        assertEquals(Collections.singletonList(null), SharingActivity.listOfType(String.class, null));
        assertEquals(Collections.singletonList(null), SharingActivity.listOfType(String.class, "a"));
        assertEquals(Collections.singletonList(null),
                SharingActivity.listOfType(String.class, new LinkedList<>(Arrays.asList("a", "b"))));
    }
}
