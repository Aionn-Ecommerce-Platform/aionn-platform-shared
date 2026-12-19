package com.aionn.platform.infrastructure.remoting;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.GenericBeanDefinition;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Bridges missing cross-service contracts ports to remote service calls over
 * Eureka + Spring Cloud LoadBalancer HTTP (internal /internal/rpc endpoints).
 *
 * Ports implemented locally (provider services) stay as in-process beans; every
 * port interface from {@code com.aionn.contracts.port.*} that has no local bean
 * gets a dynamic proxy pointing at {@code aionn-<domain>-service}.
 */
@Configuration
public class RemotePortClientConfiguration implements BeanFactoryPostProcessor {

    public static final String LOAD_BALANCED_BUILDER_BEAN = "aionnLoadBalancedRestClientBuilder";

    @Bean(name = LOAD_BALANCED_BUILDER_BEAN)
    @LoadBalanced
    public RestClient.Builder aionnLoadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        if (!(beanFactory instanceof BeanDefinitionRegistry registry)) {
            return;
        }
        for (Class<?> portInterface : RemotePortSupport.portInterfaces()) {
            String[] localBeans = beanFactory.getBeanNamesForType(portInterface, true, false);
            if (localBeans.length == 0) {
                GenericBeanDefinition definition = new GenericBeanDefinition();
                definition.setBeanClass(RemotePortProxyFactoryBean.class);
                definition.getPropertyValues().add("portInterface", portInterface);
                definition.setRole(org.springframework.beans.factory.config.BeanDefinition.ROLE_INFRASTRUCTURE);
                registry.registerBeanDefinition("remotePort:" + portInterface.getSimpleName(), definition);
            }
        }
    }
}
