#!/usr/bin/env python3
"""Download a URL with parallel HTTP range requests.

Usage: parallel_download.py URL OUT_FILE [--chunk-mb N] [--workers N]
Writes into a sparse OUT_FILE, retries failed ranges, and prints progress.
"""
import argparse
import concurrent.futures
import hashlib
import os
import sys
import threading
import time
import urllib.request

UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) parallel-download"


def head_size(url):
    req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=60) as r:
        length = r.headers.get("Content-Length")
        if not length:
            raise RuntimeError("no Content-Length from server")
        return int(length)


def fetch_range(url, start, end, out_path, stop):
    """Download [start, end] inclusive and write at offset; retry."""
    last_err = None
    for attempt in range(20):
        if stop.is_set():
            raise RuntimeError("stopped")
        try:
            req = urllib.request.Request(
                url, headers={"User-Agent": UA, "Range": f"bytes={start}-{end}"}
            )
            with urllib.request.urlopen(req, timeout=120) as r:
                if r.status not in (200, 206):
                    raise RuntimeError(f"HTTP {r.status}")
                pos = start
                with open(out_path, "r+b") as f:
                    while True:
                        block = r.read(1024 * 1024)
                        if not block:
                            break
                        f.seek(pos)
                        f.write(block)
                        pos += len(block)
                if pos != end + 1:
                    raise RuntimeError(f"short read {pos - start}/{end - start + 1}")
            return end - start + 1
        except Exception as e:  # noqa: BLE001
            last_err = e
            time.sleep(min(2 ** attempt, 20))
    raise RuntimeError(f"range {start}-{end} failed: {last_err}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("url")
    ap.add_argument("out")
    ap.add_argument("--chunk-mb", type=int, default=4)
    ap.add_argument("--workers", type=int, default=16)
    ap.add_argument("--expect-sha256", default=None)
    ap.add_argument("--resume", action="store_true",
                    help="keep an existing file and re-fetch only chunks that contain a zero 1 MiB block")
    args = ap.parse_args()

    total = head_size(args.url)
    print(f"total: {total} bytes ({total / 1048576:.1f} MiB)", flush=True)
    chunk = args.chunk_mb * 1024 * 1024
    all_ranges = [(s, min(s + chunk - 1, total - 1)) for s in range(0, total, chunk)]

    if args.resume and os.path.exists(args.out) and os.path.getsize(args.out) == total:
        missing = set()
        block = 1024 * 1024
        with open(args.out, "rb") as f:
            index = 0
            while True:
                b = f.read(block)
                if not b:
                    break
                if b.count(0) == len(b):
                    missing.add((index * block) // chunk)
                index += 1
        ranges = [r for i, r in enumerate(all_ranges) if i in missing]
        print(f"resume: {len(missing)} chunks to fetch "
              f"({sum(hi - lo + 1 for lo, hi in ranges) / 1048576:.1f} MiB)", flush=True)
    else:
        ranges = all_ranges
        # Preallocate a sparse file.
        with open(args.out, "wb") as f:
            f.truncate(total)

    done = 0
    grand_total = sum(hi - lo + 1 for lo, hi in ranges)
    done_lock = threading.Lock()
    stop = threading.Event()
    t0 = time.time()

    def task(rng):
        nonlocal done
        n = fetch_range(args.url, rng[0], rng[1], args.out, stop)
        with done_lock:
            done += n
            elapsed = time.time() - t0
            print(
                f"\r{done / 1048576:.1f}/{grand_total / 1048576:.1f} MiB "
                f"({done / elapsed / 1048576:.2f} MiB/s)",
                end="",
                flush=True,
            )
        return n

    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as ex:
            futs = [ex.submit(task, r) for r in ranges]
            for fut in concurrent.futures.as_completed(futs):
                fut.result()
    except BaseException:
        stop.set()
        raise

    print("\ndownload complete; hashing...", flush=True)
    h = hashlib.sha256()
    with open(args.out, "rb") as f:
        for block in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(block)
    digest = h.hexdigest()
    print(f"sha256: {digest}")
    if args.expect_sha256 and digest != args.expect_sha256:
        print("SHA256 MISMATCH", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
