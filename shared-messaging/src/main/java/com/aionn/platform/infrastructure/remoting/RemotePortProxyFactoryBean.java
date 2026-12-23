package com.aionn.platform.infrastructure.remoting;

import org.springframework.beans.factory.FactoryBean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Proxy;
import java.net.http.HttpClient;

public class RemotePortProxyFactoryBean implements FactoryBean<Object> {

    private Class<?> portInterface;

    public void setPortInterface(Class<?> portInterface) {
        this.portInterface = portInterface;
    }

    @Override
    public Object getObject() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(RemotePortSupport.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(RemotePortSupport.readTimeout());
        RestClient client = RestClient.builder()
                .requestFactory(requestFactory)
                .requestInterceptor(new RemotePortTraceContextInterceptor())
                .build();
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
}
