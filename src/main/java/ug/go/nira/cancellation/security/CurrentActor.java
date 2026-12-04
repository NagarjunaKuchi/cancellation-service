package ug.go.nira.cancellation.security;

import java.lang.annotation.*;

/** Controller parameter that receives the authenticated {@link Actor}. */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentActor {}
