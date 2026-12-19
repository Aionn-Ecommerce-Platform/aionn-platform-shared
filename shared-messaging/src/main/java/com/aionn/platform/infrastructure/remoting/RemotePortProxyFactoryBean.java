package com.aionn.platform.infrastructure.remoting;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Proxy;

public class RemotePortProxyFactoryBean implements FactoryBean<Object>, BeanFactoryAware {

    private Class<?> portInterface;
    private BeanFactory beanFactory;

    public void setPortInterface(Class<?> portInterface) {
        this.portInterface = portInterface;
    }

    @Override
    public Object getObject() {
        RestClient.Builder builder = beanFactory.getBean(
                RemotePortClientConfiguration.LOAD_BALANCED_BUILDER_BEAN, RestClient.Builder.class);
        RestClient client = builder.build();
        return Proxy.newProxyInstance(
                portInterface.getClassLoader(),
                new Class<?>[]{portInterface},
                new RemotePortInvocationHandler(portInterface, client));
    }

    @Override
    public Class<?> getObjectType() {
        return portInterface;
    }

    @Override
    public boolean isSingleton() {
        return true;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }
}
