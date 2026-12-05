package com.jobplatform;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Context load. Needs a reachable MongoDB (MONGODB_URI). The data migration is switched off here so the test does not
 * touch data. For CI without MongoDB, run the Mockito tests only: mvn test -Dtest='!JobPlatformApplicationTests'
 */
@SpringBootTest(properties = {"app.migration.enabled=false", "app.cv.sweeper.enabled=false"})
class JobPlatformApplicationTests {

    @Test
    void contextLoads() {
    }
}
