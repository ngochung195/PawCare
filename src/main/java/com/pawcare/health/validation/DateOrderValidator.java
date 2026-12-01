package com.pawcare.health.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.BeanWrapperImpl;

import java.time.LocalDate;

public class DateOrderValidator implements ConstraintValidator<ValidDateOrder, Object> {

    private String startField;
    private String endField;
    private String message;

    @Override
    public void initialize(ValidDateOrder annotation) {
        this.startField = annotation.startField();
        this.endField = annotation.endField();
        this.message = annotation.message();
    }

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        BeanWrapperImpl wrapper = new BeanWrapperImpl(value);
        Object startObj = wrapper.getPropertyValue(startField);
        Object endObj = wrapper.getPropertyValue(endField);

        if (!(startObj instanceof LocalDate startDate) || !(endObj instanceof LocalDate endDate)) {
            return true;
        }

        if (endDate.isBefore(startDate)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(message)
                    .addPropertyNode(endField)
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
