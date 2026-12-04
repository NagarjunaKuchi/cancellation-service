package ug.go.nira.cancellation.web;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.ActorResolver;
import ug.go.nira.cancellation.security.CurrentActor;

/** Lets controllers declare {@code @CurrentActor Actor actor} instead of looking the caller up themselves. */
@Configuration
@RequiredArgsConstructor
class WebConfig implements WebMvcConfigurer {
    private final ActorResolver actors;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new HandlerMethodArgumentResolver() {
            @Override public boolean supportsParameter(MethodParameter p) {
                return p.hasParameterAnnotation(CurrentActor.class) && Actor.class.isAssignableFrom(p.getParameterType());
            }
            @Override public Object resolveArgument(MethodParameter p, ModelAndViewContainer m, NativeWebRequest r, WebDataBinderFactory f) {
                return actors.current();
            }
        });
    }
}
