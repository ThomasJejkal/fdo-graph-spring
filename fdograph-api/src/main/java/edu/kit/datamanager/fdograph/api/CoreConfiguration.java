package edu.kit.datamanager.fdograph.api;

import edu.kit.datamanager.fdograph.core.FdoGraphCoreConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Brings in the graph services; a configuration of its own, so web slices leave it out. */
@Configuration(proxyBeanMethods = false)
@Import(FdoGraphCoreConfiguration.class)
public class CoreConfiguration {
}