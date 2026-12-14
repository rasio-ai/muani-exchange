package com.rasio.shared.util;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
/**
 * Kelas utilitas ini hanya untuk kelas enum yang memiliki typeName dan typeCode, misalnya enum yang didefinisikan seperti ADMIN(typeName,typeCode)
 *
 * ClassName: EnumOperatorUtil.java
 */
public class EnumHelperUtil{
    /**
     * Untuk indexOf, parameter ordinal menunjukkan urutan nilai enum dalam kelas enum yang ditentukan, dimulai dari 0
     * T
     * @param clazz
     * @param ordinal
     * @return
     */
    public static <T extends Enum<T>> T indexOf(Class<T> clazz, int ordinal){
        return (T) clazz.getEnumConstants()[ordinal];
    }
    /**
     * Untuk nameOf, parameter name menyatakan nama nilai enum, biasanya ditulis dengan huruf kapital dan garis bawah
     * T
     * @param clazz
     * @param name
     * @return Enum T
     */
    public static <T extends Enum<T>> T nameOf(Class<T> clazz, String name){

        return (T) Enum.valueOf(clazz, name);
    }
    /**
     * Ambil nilai enum berdasarkan typeCode yang sesuai
     * T
     * @param clazz    Objek class untuk kelas enum
     * @param getTypeCodeMethodName  Metode get untuk typeCode yang diteruskan
     * @param typeCode  Nilai typeCode yang diteruskan bertipe String pada metode ini
     * @return
     */
    public static <T extends Enum<T>> T getByStringTypeCode(Class<T> clazz,String getTypeCodeMethodName, String typeCode){
        T result = null;
        try{
            T[] arr = clazz.getEnumConstants();
            Method targetMethod = clazz.getDeclaredMethod(getTypeCodeMethodName);
            String typeCodeVal = null;
            for(T entity:arr){
                typeCodeVal = targetMethod.invoke(entity).toString();
                if(typeCodeVal.contentEquals(typeCode)){
                    result = entity;
                    break;
                }
            }
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (InvocationTargetException e) {
            e.printStackTrace();
        } catch (NoSuchMethodException e) {
            e.printStackTrace();
        } catch (SecurityException e) {
            e.printStackTrace();
        }
        return result;
    }

    /**
     * Ambil nilai enum berdasarkan typeCode yang sesuai
     * T
     * @param clazz    Objek class untuk kelas enum
     * @param getTypeCodeMethodName  Metode get untuk typeCode yang diteruskan
     * @param typeCode  Nilai typeCode yang diteruskan bertipe Integer pada metode ini
     * @return
     */
    public static <T extends Enum<T>> T getByIntegerTypeCode(Class<T> clazz,String getTypeCodeMethodName, Integer typeCode){
        T result = null;
        try{
            T[] arr = clazz.getEnumConstants();
            Method targetMethod = clazz.getDeclaredMethod(getTypeCodeMethodName);
            Integer typeCodeVal = null;
            for(T entity:arr){
                typeCodeVal = Integer.valueOf(targetMethod.invoke(entity).toString());
                if(typeCodeVal.equals(typeCode)){
                    result = entity;
                    break;
                }
            }
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (InvocationTargetException e) {
            e.printStackTrace();
        } catch (NoSuchMethodException e) {
            e.printStackTrace();
        } catch (SecurityException e) {
            e.printStackTrace();
        }
        return result;
    }
    /**
     * Ambil nilai enum berdasarkan typeName yang sesuai
     * T
     * @param clazz   Objek class untuk kelas enum
     * @param getTypeNameMethodName  Metode get untuk typeName yang diteruskan
     * @param typeName Nilai typeName yang diteruskan bertipe String pada metode ini
     * @return
     */
    public static <T extends Enum<T>> T getByStringTypeName(Class<T> clazz,String getTypeNameMethodName, String typeName){
        T result = null;
        try{
            T[] arr = clazz.getEnumConstants();
            Method targetMethod = clazz.getDeclaredMethod(getTypeNameMethodName);
            String typeNameVal = null;
            for(T entity:arr){
                typeNameVal = targetMethod.invoke(entity).toString();
                if(typeNameVal.contentEquals(typeName)){
                    result = entity;
                    break;
                }
            }
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (InvocationTargetException e) {
            e.printStackTrace();
        } catch (NoSuchMethodException e) {
            e.printStackTrace();
        } catch (SecurityException e) {
            e.printStackTrace();
        }
        return result;
    }
}