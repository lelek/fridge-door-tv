package net.gebarowski.fridgedoor.googlephotos;

import net.gebarowski.fridgedoor.R;

/** A class rather than an enum: d8 8.2.2 crashes on this enum's bytecode from javac 21. */
final class SyncProblem {
    static final SyncProblem NONE = new SyncProblem("NONE", 0);
    static final SyncProblem NO_CLIENT = new SyncProblem("NO_CLIENT", R.string.gp_problem_no_client);
    static final SyncProblem SIGN_IN_REFUSED = new SyncProblem("SIGN_IN_REFUSED", R.string.gp_problem_sign_in_refused);
    static final SyncProblem NOT_ALLOWED = new SyncProblem("NOT_ALLOWED", R.string.gp_problem_not_allowed);
    static final SyncProblem NO_GOOGLE_PHOTOS = new SyncProblem("NO_GOOGLE_PHOTOS", R.string.gp_problem_no_google_photos);
    static final SyncProblem NO_PHOTOS = new SyncProblem("NO_PHOTOS", R.string.gp_problem_no_photos);
    static final SyncProblem PICKING_EXPIRED = new SyncProblem("PICKING_EXPIRED", R.string.gp_problem_picking_expired);
    static final SyncProblem ACCESS_REVOKED = new SyncProblem("ACCESS_REVOKED", R.string.gp_problem_access_revoked);
    static final SyncProblem NETWORK = new SyncProblem("NETWORK", R.string.gp_problem_network);

    private static final SyncProblem[] ALL = {
            NONE, NO_CLIENT, SIGN_IN_REFUSED, NOT_ALLOWED, NO_GOOGLE_PHOTOS, NO_PHOTOS, PICKING_EXPIRED, ACCESS_REVOKED, NETWORK};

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
        if (api.is("access_denied")) return SIGN_IN_REFUSED;
        if (api.is("invalid_grant") || api.httpCode == 401) return ACCESS_REVOKED;
        if (api.is("PERMISSION_DENIED") || api.is("invalid_client") || api.is("invalid_scope")) return NOT_ALLOWED;
        if (api.is("FAILED_PRECONDITION")) return NO_GOOGLE_PHOTOS;
        return NETWORK;
    }
}
