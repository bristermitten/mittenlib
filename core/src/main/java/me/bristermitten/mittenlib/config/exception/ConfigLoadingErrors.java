package me.bristermitten.mittenlib.config.exception;

import java.util.List;
import me.bristermitten.mittenlib.config.tree.DataTree;
import me.bristermitten.mittenlib.config.tree.DataTreeTransforms;

public class ConfigLoadingErrors {

    /**
     * Creates an exception to use when a value cannot be deserialized as it is not found (i.e. is
     * null)
     *
     * @param fieldName the name of the field that is trying to be deserialized
     * @param typeName the name of the type that is trying to be deserialized
     * @param enclosingClass the name of the enclosing class
     * @return the exception to throw
     */
    public static RuntimeException notFoundException(
            String fieldName, String typeName, Class<?> enclosingClass, String keyName) {
        return new PropertyNotFoundException(enclosingClass, fieldName, typeName, keyName);
    }

    public static RuntimeException invalidPropertyTypeException(
            Class<?> enclosingClass, String propertyName, String expectedType, Object actualValue) {
        return new IllegalArgumentException("Invalid value for property "
                + enclosingClass.getSimpleName()
                + "."
                + propertyName
                + ", expected value of type "
                + expectedType
                + " but got value "
                + actualValue
                + " of type "
                + actualValue.getClass());
    }

    public static RuntimeException noUnionMatch() {
        return new IllegalArgumentException("No union alternatives matched.");
    }

    public static RuntimeException noUnionMatch(List<Exception> failures) {
        StringBuilder message = new StringBuilder("No union alternatives matched.");
        for (Exception failure : failures) {
            message.append("\n- ").append(failure.getMessage() != null ? failure.getMessage() : failure);
        }
        return new IllegalArgumentException(message.toString());
    }

    public static RuntimeException unionAlternativeNeedsMap(String alternative, Object actual) {
        return new IllegalArgumentException(alternative + " needs a map, got " + readable(actual));
    }

    public static RuntimeException missingUnionTag(String key, List<String> expected) {
        return new IllegalArgumentException(
                "Missing union tag \"" + key + "\", expected one of: " + String.join(", ", expected));
    }

    public static RuntimeException unknownUnionTag(String key, Object actual, List<String> expected) {
        return new IllegalArgumentException("Unknown union tag " + describeTag(actual) + " for \"" + key
                + "\", expected one of: " + String.join(", ", expected));
    }

    public static RuntimeException mismatchedUnionTag(String key, Object actual, String expected) {
        return new IllegalArgumentException(
                "Union tag \"" + key + "\" is " + describeTag(actual) + ", expected " + expected);
    }

    private static String describeTag(Object actual) {
        Object value = readable(actual);
        // YAML reads unquoted 1 or on as a number or a boolean, which never matches a tag
        return value instanceof String ? (String) value : value + " (not text, quote it in the file)";
    }

    private static Object readable(Object value) {
        return value instanceof DataTree ? DataTreeTransforms.toPOJO((DataTree) value) : value;
    }

    public static RuntimeException invalidEnumException(
            Class<? extends Enum<?>> enumClass, String propertyName, Object actualValue) {
        return new InvalidEnumValueException(enumClass, propertyName, actualValue);
    }

    public static RuntimeException defaultValueProxyException(Class<?> configClass, String propertyName) {
        return new UnsupportedOperationException(
                "Default value proxy called for property " + configClass.getSimpleName() + "." + propertyName + "!");
    }
}
