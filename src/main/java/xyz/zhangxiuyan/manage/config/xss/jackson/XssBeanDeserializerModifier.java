package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.deser.BeanDeserializerBuilder;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.SettableBeanProperty;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 遍历 bean 属性；对 String 属性按 @XssPolicy 替换 deserializer。
 * <p>
 * 默认 NONE — 不做清洗，依赖前端框架转义 + Bean Validation 约束输入。
 * 仅在字段显式标注 {@link XssPolicy}（如 RICH_TEXT / STRIP_HTML）时才介入。
 * 这是企业主流做法：输入层不默认 sanitize，输出层 / 已知富文本字段才处理。
 */
public class XssBeanDeserializerModifier extends BeanDeserializerModifier {

    @Override
    public BeanDeserializerBuilder updateBuilder(DeserializationConfig config,
                                                 BeanDescription beanDesc,
                                                 BeanDeserializerBuilder builder) {
        List<SettableBeanProperty> replacements = new ArrayList<>();
        Iterator<SettableBeanProperty> it = builder.getProperties();
        while (it.hasNext()) {
            SettableBeanProperty prop = it.next();
            if (!String.class.equals(prop.getType().getRawClass())) {
                continue;
            }
            XssPolicy ann = prop.getAnnotation(XssPolicy.class);
            if (ann == null) {
                continue;
            }
            Policy policy = ann.value();
            if (policy == Policy.NONE) {
                continue;
            }
            replacements.add(prop.withValueDeserializer(new XssStringDeserializer(policy)));
        }
        for (SettableBeanProperty replacement : replacements) {
            builder.addOrReplaceProperty(replacement, true);
        }
        return builder;
    }
}
