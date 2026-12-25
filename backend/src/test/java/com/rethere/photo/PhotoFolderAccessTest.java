package com.rethere.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 저장한 파일과 폴더의 목록이 주소로 열리지 않는다. 사진은 조회 API로만 나간다 (#36). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PhotoFolderAccessTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @TempDir
    static Path temp;

    @DynamicPropertySource
    static void photoDir(DynamicPropertyRegistry registry) {
        registry.add("PHOTO_DIR", () -> temp.resolve(".photos").toString());
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    PhotoStorage photos;

    @Test
    void 파일의_이름을_알아도_주소로_열_수_없다() throws Exception {
        String name = photos.save("사진".getBytes()).toString();
        assertThat(temp.resolve(".photos").resolve(name)).exists();

        for (String path : new String[] {"/" + name, "/.photos/" + name, "/photos/" + name, "/.photos/", "/photos"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(content().string(""));
            mvc.perform(get(path).with(user("1"))).andExpect(status().isForbidden()).andExpect(content().string(""));
        }
    }
}
