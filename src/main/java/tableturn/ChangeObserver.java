package tableturn;

/** Receives a notification when observable application state changes. */
@FunctionalInterface
public interface ChangeObserver {
    /**
     * Handles a committed state revision.
     *
     * @param revision monotonically increasing change revision
     */
    void onChange(long revision);
}
