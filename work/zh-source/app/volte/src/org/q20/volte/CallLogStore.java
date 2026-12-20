// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The system call log (CallLog.Calls): one row per finished call, so that the record appears in
// Android's own call history as well as this app's list. Writing needs WRITE_CALL_LOG, granted by
// hand (pm grant org.q20.volte android.permission.WRITE_CALL_LOG) because only a platform app
// holds it at install time.

package org.q20.volte;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;

public final class CallLogStore {
    /** A row of the list in HistoryActivity. */
    public static final class Entry {
        public String number = "";
        public String name = "";
        public int type;
        public long dateMs;
        public long durationSec;
        public boolean isNew;
    }

    private CallLogStore() {
    }

    /**
     * One finished call. Answered incoming and outgoing calls use the duration of the call;
     * a call that never became active (missed, declined, not answered) has 0.
     */
    public static void record(Context ctx, String number, int type, long dateMs, long durationSec) {
        if (number == null || number.length() == 0 || "restricted".equals(number)) {
            return;
        }
        ContentValues v = new ContentValues();
        v.put(CallLog.Calls.NUMBER, number);
        v.put(CallLog.Calls.DATE, dateMs);
        v.put(CallLog.Calls.DURATION, Math.max(0, durationSec));
        v.put(CallLog.Calls.TYPE, type);
        v.put(CallLog.Calls.NEW, 1);
        try {
            ctx.getContentResolver().insert(CallLog.Calls.CONTENT_URI, v);
        } catch (Throwable t) {
            android.util.Log.w("CallLog", "insert: " + t);
        }
    }

    /**
     * The rows of the call log, newest first. filter is a CallLog type (or -1 for all).
     * A missing READ_CALL_LOG leaves the list empty.
     */
    public static Entry[] query(Context ctx, int filter, int limit) {
        String[] proj = {
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.NEW,
        };
        String where = filter > 0 ? CallLog.Calls.TYPE + "=?" : null;
        String[] args = filter > 0 ? new String[]{String.valueOf(filter)} : null;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, proj, where, args,
                    CallLog.Calls.DEFAULT_SORT_ORDER);
        } catch (Throwable t) {
            android.util.Log.w("CallLog", "query: " + t);
            return new Entry[0];
        }
        if (c == null) {
            return new Entry[0];
        }
        Entry[] out = new Entry[Math.max(0, limit)];
        int n = 0;
        try {
            while (c.moveToNext() && n < out.length) {
                Entry e = new Entry();
                e.number = c.getString(c.getColumnIndexOrThrow(CallLog.Calls.NUMBER));
                String name = c.getString(c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME));
                e.name = name == null ? "" : name;
                e.type = c.getInt(c.getColumnIndexOrThrow(CallLog.Calls.TYPE));
                e.dateMs = c.getLong(c.getColumnIndexOrThrow(CallLog.Calls.DATE));
                e.durationSec = c.getLong(c.getColumnIndexOrThrow(CallLog.Calls.DURATION));
                e.isNew = c.getInt(c.getColumnIndexOrThrow(CallLog.Calls.NEW)) != 0;
                out[n++] = e;
            }
        } catch (Throwable t) {
            android.util.Log.w("CallLog", "read: " + t);
        } finally {
            c.close();
        }
        if (n == out.length) {
            return out;
        }
        Entry[] cut = new Entry[n];
        System.arraycopy(out, 0, cut, 0, n);
        return cut;
    }

    /** The number of the most recent call of one type (or -1 for any), or "" when there is none. */
    public static String lastNumber(Context ctx, int filter) {
        Entry[] list = query(ctx, filter, 1);
        return list.length > 0 ? list[0].number : "";
    }

    /** Removes every row of the call log. A missing WRITE_CALL_LOG removes nothing. */
    public static void clear(Context ctx) {
        try {
            ctx.getContentResolver().delete(CallLog.Calls.CONTENT_URI, null, null);
        } catch (Throwable t) {
            android.util.Log.w("CallLog", "clear: " + t);
        }
    }

    /** Marks the rows as seen, so the next open of the system call history shows no badge. */
    public static void markAllSeen(Context ctx) {
        ContentValues v = new ContentValues();
        v.put(CallLog.Calls.NEW, 0);
        try {
            ctx.getContentResolver().update(CallLog.Calls.CONTENT_URI, v, CallLog.Calls.NEW + "=1", null);
        } catch (Throwable t) {
            android.util.Log.w("CallLog", "seen: " + t);
        }
    }
}
