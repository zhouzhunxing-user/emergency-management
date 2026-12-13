package com.jtzn.emergency;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * 应急管理模块后端服务启动类
 */
@EnableScheduling
@SpringBootApplication
@EnableMethodSecurity
@MapperScan({"com.jtzn.emergency.duty.mapper", "com.jtzn.emergency.system.mapper",
        "com.jtzn.emergency.resource.mapper", "com.jtzn.emergency.plan.mapper",
        "com.jtzn.emergency.event.mapper", "com.jtzn.emergency.common.attachment.mapper",
        "com.jtzn.emergency.common.approval.mapper", "com.jtzn.emergency.common.sequence.mapper",
        "com.jtzn.emergency.integration.mapper", "com.jtzn.emergency.evaluation.mapper",
        "com.jtzn.emergency.visualization.mapper"})
public class EmergencyManagementApplication {

    /**
     * 服务入口
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(EmergencyManagementApplication.class, args);
    }
}
