"""In-memory limiters. Correct for ONE process; use a shared store (e.g. Redis) for multi-worker deployments."""
import threading
import time
from collections import deque


class SlidingWindowLimiter:
    def __init__(self, limit: int, window_s: float, clock=time.monotonic, max_keys: int = 10000):
        self.limit, self.window, self.clock, self.max_keys = limit, window_s, clock, max_keys
        self._hits = {}
        self._lock = threading.Lock()

    def allow(self, key: str) -> bool:
        now = self.clock()
        with self._lock:
            if len(self._hits) > self.max_keys:
                self._hits = {k: q for k, q in self._hits.items() if q and now - q[-1] < self.window}
            q = self._hits.setdefault(key, deque())
            while q and now - q[0] >= self.window:
                q.popleft()
            if len(q) >= self.limit:
                return False
            q.append(now)
            return True


class LoginThrottle:
    """Blocks further attempts for a key after `max_failures` failures within `window_s`."""

    def __init__(self, max_failures=5, window_s=900, clock=time.monotonic):
        self.max, self.window, self.clock = max_failures, window_s, clock
        self._fails = {}
        self._lock = threading.Lock()

    def blocked(self, key: str) -> bool:
        now = self.clock()
        with self._lock:
            q = self._fails.get(key, deque())
            while q and now - q[0] >= self.window:
                q.popleft()
            return len(q) >= self.max

    def record_failure(self, key: str):
        with self._lock:
            self._fails.setdefault(key, deque()).append(self.clock())

    def reset(self, key: str):
        with self._lock:
            self._fails.pop(key, None)
