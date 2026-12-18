package com.shu.campusbuddy.credit;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers module D's configuration without touching the shared application class or module A. */
@Configuration
@EnableConfigurationProperties(CreditProperties.class)
class CreditInfrastructure {}
