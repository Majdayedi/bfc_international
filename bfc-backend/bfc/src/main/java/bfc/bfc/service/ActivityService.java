package bfc.bfc.service;

import bfc.bfc.entities.ActivityLog;
import bfc.bfc.entities.User;
import bfc.bfc.repository.ActivityLogRepository;
import bfc.bfc.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ActivityService {

    private static final Logger log = LoggerFactory.getLogger(ActivityService.class);

    /** Keep the table small forever: only the newest 1,000 actions are kept. */
    private static final int MAX_LOGS = 1000;

    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;

    public ActivityService(ActivityLogRepository activityLogRepository, UserRepository userRepository) {
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
    }

    public void record(User user, String action, String section, String itemLabel) {
        try {
            activityLogRepository.save(ActivityLog.builder()
                    .userId(user.getId())
                    .userName(user.getName())
                    .action(action)
                    .section(section)
                    .itemLabel(itemLabel)
                    .createdAt(Instant.now())
                    .build());
            trim();
        } catch (Exception e) {
            // Logging an activity must never break the actual save.
            log.warn("Could not record activity: {}", e.getMessage());
        }
    }

    private void trim() {
        long count = activityLogRepository.count();
        if (count <= MAX_LOGS) {
            return;
        }
        long excess = count - MAX_LOGS;
        List<ActivityLog> oldest = activityLogRepository.findTop1000ByOrderByIdAsc();
        int removeCount = (int) Math.min(excess, oldest.size());
        if (removeCount > 0) {
            activityLogRepository.deleteAll(oldest.subList(0, removeCount));
        }
    }

    public Map<String, Object> getFeed(User current) {
        Long currentId = current != null ? current.getId() : null;

        List<Map<String, Object>> items = new ArrayList<>();
        for (ActivityLog entry : activityLogRepository.findTop50ByOrderByCreatedAtDesc()) {
            // Skip old entries with no known section (shown as "an item").
            if (entry.getSection() == null || entry.getSection().isBlank() || "item".equals(entry.getSection())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", entry.getId());
            item.put("userName", entry.getUserName());
            item.put("action", entry.getAction());
            item.put("section", entry.getSection());
            item.put("itemLabel", entry.getItemLabel());
            item.put("createdAt", entry.getCreatedAt());
            item.put("own", currentId != null && currentId.equals(entry.getUserId()));
            items.add(item);
        }

        long unreadCount = 0;
        if (currentId != null) {
            Instant seenAt = current.getNotificationsSeenAt();
            unreadCount = seenAt == null
                    ? activityLogRepository.countValidSectionByUserIdNot(currentId)
                    : activityLogRepository.countValidSectionByCreatedAtAfterAndUserIdNot(currentId, seenAt);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("unreadCount", unreadCount);
        return result;
    }

    public void markRead(User current) {
        if (current == null || current.getId() == null) {
            return;
        }
        User stored = userRepository.findById(current.getId()).orElse(current);
        stored.setNotificationsSeenAt(Instant.now());
        userRepository.save(stored);
    }
}
