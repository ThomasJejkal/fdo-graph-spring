package edu.kit.datamanager.fdograph.core;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the graph services of this module. Applications pull it in with {@code @Import}, as
 * their own package is not a parent of this one.
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = FdoGraphCoreConfiguration.class)
@EnableConfigurationProperties(FdoGraphProperties.class)
public class FdoGraphCoreConfiguration {
}
