package wallhex.crawler.queue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.TaskKey;
import wallhex.crawler.model.TaskStatus;

public class TaskQueue {

  private final Deque<CrawlTask> pending = new ArrayDeque<>();
  private final Map<TaskKey, TaskStatus> statuses = new HashMap<>();

  public boolean enqueue(CrawlTask task) {
    if (statuses.putIfAbsent(task.key(), TaskStatus.PENDING) != null) {
      return false;
    }
    pending.add(task);
    return true;
  }

  public Optional<CrawlTask> dequeue() {
    CrawlTask task = pending.pollFirst();
    if (task == null) {
      return Optional.empty();
    }
    statuses.put(task.key(), TaskStatus.RUNNING);
    return Optional.of(task);
  }

  public void complete(CrawlTask task) {
    finish(task, TaskStatus.COMPLETED);
  }

  public void fail(CrawlTask task) {
    finish(task, TaskStatus.FAILED);
  }

  public Optional<TaskStatus> statusOf(CrawlTask task) {
    return Optional.ofNullable(statuses.get(task.key()));
  }

  public int pendingCount() {
    return pending.size();
  }

  public int executedCount() {
    return statuses.size() - pending.size();
  }

  private void finish(CrawlTask task, TaskStatus target) {
    Optional<TaskStatus> current = statusOf(task);
    if (!current.equals(Optional.of(TaskStatus.RUNNING))) {
      throw new IllegalStateException(
          "Cannot move task " + task.key() + " to " + target + ": current status is " + current);
    }
    statuses.put(task.key(), target);
  }
}
