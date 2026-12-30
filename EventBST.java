package eventhub.ds;

import eventhub.model.Event;
import eventhub.model.EventKey;
import java.util.ArrayList;
import java.util.List;

/**
 * Custom binary search tree that indexes events by (start date-time, event ID),
 * giving chronological browsing through a recursive in-order traversal.
 * <ul>
 *   <li>Ordering rule: smaller keys go left, larger keys go right.</li>
 *   <li>Duplicate policy: inserting an existing key is rejected and the tree is unchanged.</li>
 *   <li>Not self-balancing: ascending input produces a skewed tree whose height approaches n.</li>
 *   <li>Insert, search, delete, and in-order traversal are all recursive; each has a base case
 *       (null node) and recursion depth bounded by the tree height.</li>
 * </ul>
 * Height is counted in levels: an empty tree has height 0 and a single node has height 1.
 */
public class EventBST {
    private static class TreeNode {
        EventKey key;
        Event ref;
        TreeNode left;
        TreeNode right;
        TreeNode(EventKey key, Event ref) { this.key = key; this.ref = ref; }
    }

    private TreeNode root;
    private int size;
    private boolean changed; // set by the recursive helpers to report whether the tree was modified

    /** Returns true if inserted, false if the key already exists. */
    public boolean insert(EventKey key, Event ref) {
        if (key == null || ref == null) {
            throw new IllegalArgumentException("Key and event are required.");
        }
        changed = false;
        root = insert(root, key, ref);
        if (changed) {
            size++;
        }
        return changed;
    }

    private TreeNode insert(TreeNode node, EventKey key, Event ref) {
        if (node == null) {                       // base case: found the empty spot
            changed = true;
            return new TreeNode(key, ref);
        }
        int c = key.compareTo(node.key);
        if (c < 0) {
            node.left = insert(node.left, key, ref);
        } else if (c > 0) {
            node.right = insert(node.right, key, ref);
        }                                         // c == 0: duplicate, tree unchanged
        return node;
    }

    /** Returns the event stored under the key, or null if absent. */
    public Event search(EventKey key) {
        return key == null ? null : search(root, key);
    }

    private Event search(TreeNode node, EventKey key) {
        if (node == null) {                       // base case: not found
            return null;
        }
        int c = key.compareTo(node.key);
        if (c == 0) {                             // base case: found
            return node.ref;
        }
        return c < 0 ? search(node.left, key) : search(node.right, key);
    }

    /** Returns true if a node was removed, false if the key was not in the tree. */
    public boolean delete(EventKey key) {
        if (key == null) {
            return false;
        }
        changed = false;
        root = delete(root, key);
        if (changed) {
            size--;
        }
        return changed;
    }

    private TreeNode delete(TreeNode node, EventKey key) {
        if (node == null) {                       // base case: key not found
            return null;
        }
        int c = key.compareTo(node.key);
        if (c < 0) {
            node.left = delete(node.left, key);
        } else if (c > 0) {
            node.right = delete(node.right, key);
        } else {
            changed = true;
            if (node.left == null) {              // zero or one child (right)
                return node.right;
            }
            if (node.right == null) {             // one child (left)
                return node.left;
            }
            TreeNode successor = node.right;      // two children: smallest node of the right subtree
            while (successor.left != null) {
                successor = successor.left;
            }
            node.key = successor.key;
            node.ref = successor.ref;
            node.right = delete(node.right, successor.key);
        }
        return node;
    }

    /** Events in chronological (key) order. O(n) time; recursion depth is the tree height. */
    public List<Event> inOrder() {
        List<Event> out = new ArrayList<>(size);
        inOrder(root, out);
        return out;
    }

    private void inOrder(TreeNode node, List<Event> out) {
        if (node == null) {                       // base case
            return;
        }
        inOrder(node.left, out);
        out.add(node.ref);
        inOrder(node.right, out);
    }

    /** Number of levels in the tree (0 when empty). */
    public int height() {
        return height(root);
    }

    private int height(TreeNode node) {
        if (node == null) {
            return 0;
        }
        return 1 + Math.max(height(node.left), height(node.right));
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    public void clear() {
        root = null;
        size = 0;
    }
}
