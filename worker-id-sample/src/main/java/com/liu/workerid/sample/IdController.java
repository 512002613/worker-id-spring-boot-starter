package com.liu.workerid.sample;

import com.liu.workerid.core.WorkerId;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exposes the current worker id over HTTP so you can see the starter working.
 *
 * @author worker-id-starter
 * @since 1.0.0
 */
@RestController
public class IdController {

    /**
     * The whole point of the starter: read the machine number from anywhere, no injection.
     * Snowflake / Leaf / any other id scheme can consume {@link WorkerId#current()}.
     *
     * @return a JSON body with {@code workerId}, {@code machineId}, {@code instanceId} and
     *         {@code allocated}
     * @since 1.0.0
     */
    @GetMapping("/worker-id")
    public Map<String, Object> workerId() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("workerId", WorkerId.current());
        body.put("machineId", WorkerId.machineId());
        body.put("instanceId", WorkerId.instanceId());
        body.put("allocated", WorkerId.allocated());
        return body;
    }
}
