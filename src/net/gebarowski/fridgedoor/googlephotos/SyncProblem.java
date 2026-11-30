package net.gebarowski.fridgedoor.googlephotos;

import net.gebarowski.fridgedoor.R;

/** A class rather than an enum: d8 8.2.2 crashes on this enum's bytecode from javac 21. */
final class SyncProblem {
    static final SyncProblem NONE = new SyncProblem("NONE", 0);
    static final SyncProblem NO_CLIENT = new SyncProblem("NO_CLIENT", R.string.gp_problem_no_client);
    static final SyncProblem NO_ALBUMS = new SyncProblem("NO_ALBUMS", R.string.gp_problem_no_albums);
    static final SyncProblem NO_PHOTOS = new SyncProblem("NO_PHOTOS", R.string.gp_problem_no_photos);
    static final SyncProblem DEVICE_REMOVED = new SyncProblem("DEVICE_REMOVED", R.string.gp_problem_device_removed);
    static final SyncProblem ACCESS_REVOKED = new SyncProblem("ACCESS_REVOKED", R.string.gp_problem_access_revoked);
    static final SyncProblem NETWORK = new SyncProblem("NETWORK", R.string.gp_problem_network);

    private static final SyncProblem[] ALL = {NONE, NO_CLIENT, NO_ALBUMS, NO_PHOTOS, DEVICE_REMOVED, ACCESS_REVOKED, NETWORK};

    final String name;
    final int message;

    private SyncProblem(String name, int message) {
        this.name = name;
        this.message = message;
    }

    static SyncProblem named(String name) {
        for (SyncProblem problem : ALL) {
            if (problem.name.equals(name)) return problem;
        }
        return NONE;
    }

    static SyncProblem of(Exception e) {
        if (!(e instanceof GoogleApiException)) return NETWORK;
        GoogleApiException api = (GoogleApiException) e;
        if (api.is("FAILED_PRECONDITION")) return NO_ALBUMS;
        if (api.is("NOT_FOUND")) return DEVICE_REMOVED;
        if (api.is("invalid_grant") || api.httpCode == 401) return ACCESS_REVOKED;
        return NETWORK;
    }
}
