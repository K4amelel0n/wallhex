package wallhex.engine.rule;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Sample;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Phase(parameters = {Sample.class, InsertionPoint.class})
public @interface Param {
  String[] names() default {};
}
