package com.rasio.shared.util;

import cn.afterturn.easypoi.exception.excel.ExcelExportException;
import cn.afterturn.easypoi.exception.excel.ExcelImportException;
import jxl.Cell;
import jxl.Sheet;
import jxl.Workbook;
import jxl.write.Label;
import jxl.write.WritableSheet;
import jxl.write.WritableWorkbook;

import javax.servlet.http.HttpServletResponse;

import com.rasio.shared.annotation.Excel;
import com.rasio.shared.annotation.ExcelSheet;
import com.rasio.shared.annotation.IgnoreExcel;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.vo.OtcOrderVO;

import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.text.SimpleDateFormat;
import java.util.*;

public class ExcelUtil  {

    /**
     * @MethodName  : listToExcel
     * @Description : Ekspor Excel (dapat diekspor ke sistem berkas lokal atau ke browser; ukuran lembar kerja dapat disesuaikan)
     * @param list      Sumber data
     * @param fields      Pemetaan antara properti kelas berbahasa Inggris dan nama kolom berbahasa Mandarin di Excel
     * Untuk mengakses properti objek yang dirujuk, gunakan format seperti ekspresi EL pada nama properti bahasa Inggris
     * Contoh: jika list berisi objek student yang memiliki properti college dan kita memerlukan nama fakultas, penulisannya seperti berikut
     * fieldMap.put("college.collegeName","Nama fakultas")
     * @param out       Stream ekspor
     * @throws ExcelExportException
     */
    public static <T>  void   listToExcel (List<T> list , Field[] fields, OutputStream out) throws ExcelExportException{

        if(list.size()==0 || list==null){
            throw new ExcelExportException("Sumber data kosong");
        }
        int sheetSize = 65535 ;
        //Buat buku kerja dan kirim ke tujuan yang ditentukan OutputStream.
        WritableWorkbook wwb;
        try {
            wwb = Workbook.createWorkbook(out);

            //Satu lembar kerja Excel 2003 memuat paling banyak 65536 baris; setelah judul kolom dikecualikan, tersisa 65535 baris data.
            //Jika jumlah baris melebihi batas, bagi data ke beberapa lembar kerja, seperti paginasi.
            //1. Hitung total lembar kerja.
            double sheetNum=Math.ceil(list.size()/new Integer(sheetSize).doubleValue());

            //2. Buat lembar kerja sesuai jumlahnya, lalu isi dengan data.
            for(int i=0; i<sheetNum; i++){
                //Jika hanya ada satu lembar kerja
                if(1==sheetNum){
                    WritableSheet sheet=wwb.createSheet(OtcOrderVO.class.getAnnotation(ExcelSheet.class).name(), i);
                    fillSheet(sheet, list, fields, 0, list.size()-1);

                    //Jika ada beberapa lembar kerja
                }else{
                    WritableSheet sheet=wwb.createSheet(OtcOrderVO.class.getAnnotation(ExcelSheet.class).name()+(i+1), i);

                    //Ambil indeks awal dan indeks akhir.
                    int firstIndex=i*sheetSize;
                    int lastIndex=(i+1)*sheetSize-1>list.size()-1 ? list.size()-1 : (i+1)*sheetSize-1;
                    //Isi lembar kerja.
                    fillSheet(sheet, list, fields, firstIndex, lastIndex);
                }
            }

            wwb.write();
            wwb.close();

        }catch (Exception e) {
            e.printStackTrace();
            //Jika berupa ExcelException, langsung lempar kembali.
            if(e instanceof ExcelExportException){
                throw (ExcelExportException)e;

                //Jika bukan, bungkus eksepsi sebagai ExcelException, lalu lempar.
            }else{
                throw new ExcelExportException("Gagal mengekspor Excel");
            }
        }

    }

    /**
     * @MethodName          : excelToList
     * @Description             : Ubah data Excel menjadi List.
     * @param in                    : Stream input yang memuat data Excel.
     * @param entityClass       : Tipe objek dalam List (setiap baris Excel dikonversi menjadi objek bertipe ini).
     * @param fieldMap          : Map yang memetakan judul kolom Excel berbahasa Mandarin ke properti kelas berbahasa Inggris.
     * @param uniqueFields  : Tentukan kombinasi kunci utama bisnis (kunci utama komposit). Kombinasi nilai kolom-kolom ini tidak boleh berulang.
     * @return                      ：List
     * @throws ExcelImportException
    */


    public static <T>  List<T>  excelToList(
            InputStream in,
            String sheetName,
            Class<T> entityClass,
            LinkedHashMap<String, String> fieldMap,
            String[] uniqueFields
    ) throws ExcelImportException{

        //Definisikan list yang akan dikembalikan.
        List<T> resultList=new ArrayList<>();

        try {

            //Buat WorkBook dari sumber data Excel.
            Workbook wb=Workbook.getWorkbook(in);
            //Ambil lembar kerja.
            Sheet sheet=wb.getSheet(sheetName);

            //Ambil jumlah baris yang terisi pada lembar kerja.
            int realRows=0;
            for(int i=0;i<sheet.getRows();i++){

                int nullCols=0;
                for(int j=0;j<sheet.getColumns();j++){
                    Cell currentCell=sheet.getCell(j,i);
                    if(currentCell==null || "".equals(currentCell.getContents().toString())){
                        nullCols++;
                    }
                }

                if(nullCols==sheet.getColumns()){
                    break;
                }else{
                    realRows++;
                }
            }


            //Jika Excel tidak berisi data, tampilkan pesan kesalahan.
            if(realRows<=1){
                throw new ExcelImportException("File Excel tidak berisi data");
            }


            Cell[] firstRow=sheet.getRow(0);

            String[] excelFieldNames=new String[firstRow.length];

            //Ambil nama kolom di Excel.
            for(int i=0;i<firstRow.length;i++){
                excelFieldNames[i]=firstRow[i].getContents().toString().trim();
            }

            //Periksa apakah semua field yang diperlukan tersedia di Excel.
            boolean isExist=true;
            List<String> excelFieldList= Arrays.asList(excelFieldNames);
            for(String cnName : fieldMap.keySet()){
                if(!excelFieldList.contains(cnName)){
                    isExist=false;
                    break;
                }
            }

            //Jika ada nama kolom yang tidak ditemukan, lempar eksepsi untuk memberi tahu kesalahannya.
            if(!isExist){
                throw new ExcelImportException("File Excel tidak memiliki semua kolom wajib atau nama kolomnya tidak sesuai");
            }


            //Simpan nama dan nomor kolom ke Map agar nomor kolom dapat dicari berdasarkan namanya.
            LinkedHashMap<String, Integer> colMap=new LinkedHashMap<String, Integer>();
            for(int i=0;i<excelFieldNames.length;i++){
                colMap.put(excelFieldNames[i], firstRow[i].getColumn());
            }



            //Periksa apakah ada baris duplikat.
            //1. Ambil kolom yang ditentukan oleh uniqueFields.
            Cell[][] uniqueCells=new Cell[uniqueFields.length][];
            for(int i=0;i<uniqueFields.length;i++){
                int col=colMap.get(uniqueFields[i]);
                uniqueCells[i]=sheet.getColumn(col);
            }

            //2. Cari baris duplikat berdasarkan kolom yang ditentukan.
            for(int i=1;i<realRows;i++){
                int nullCols=0;
                for(int j=0;j<uniqueFields.length;j++){
                    String currentContent=uniqueCells[j][i].getContents();
                    Cell sameCell=sheet.findCell(currentContent,
                            uniqueCells[j][i].getColumn(),
                            uniqueCells[j][i].getRow()+1,
                            uniqueCells[j][i].getColumn(),
                            uniqueCells[j][realRows-1].getRow(),
                            true);
                    if(sameCell!=null){
                        nullCols++;
                    }
                }

                if(nullCols==uniqueFields.length){
                    throw new ExcelImportException("File Excel berisi baris duplikat. Silakan periksa kembali.");
                }
            }

            //Ubah lembar kerja menjadi list.
            for(int i=1;i<realRows;i++){
                //Buat objek baru untuk hasil konversi.
                T entity=entityClass.newInstance();

                //Isi nilai field pada objek.
                for(Map.Entry<String, String> entry : fieldMap.entrySet()){
                    //Ambil nama field berbahasa Mandarin.
                    String cnNormalName=entry.getKey();
                    //Ambil nama field berbahasa Inggris.
                    String enNormalName=entry.getValue();
                    //Ambil nomor kolom berdasarkan nama field berbahasa Mandarin.
                    int col=colMap.get(cnNormalName);

                    //Ambil isi sel saat ini.
                    String content=sheet.getCell(col, i).getContents().toString().trim();

                    //Tetapkan nilai pada objek.
                    setFieldValueByName(enNormalName, content, entity);
                }

                resultList.add(entity);
            }
        } catch(Exception e){
            e.printStackTrace();
            //Jika berupa ExcelException, langsung lempar kembali.
            if(e instanceof ExcelImportException){
                throw (ExcelImportException)e;

                //Jika bukan, bungkus eksepsi sebagai ExcelException, lalu lempar.
            }else{
                e.printStackTrace();
                throw new ExcelImportException("Gagal mengimpor Excel");
            }
        }
        return resultList;
    }


/**
 * Metode bantu privat
 */

/**
     * @MethodName  : getFieldValueByName
     * @Description : Ambil nilai field berdasarkan namanya.
     * @param fieldName Nama field
     * @param o Objek
     * @return  Nilai field
*/


    private static  Object getFieldValueByName(String fieldName, Object o) throws Exception{

        Object value=null;
        Field field=getFieldByName(fieldName, o.getClass());

        if(field !=null){
            field.setAccessible(true);
            value=field.get(o);
        }else{
            throw new ExcelImportException(o.getClass().getSimpleName() + " tidak memiliki atribut bernama "+fieldName);
        }

        return value;
    }

/**
     * @MethodName  : getFieldByName
     * @Description : Ambil field berdasarkan namanya.
     * @param fieldName Nama field
     * @param clazz Kelas yang memuat field tersebut
     * @return Field

*/

    private static Field getFieldByName(String fieldName, Class<?>  clazz){
        //Ambil semua field kelas ini.
        Field[] selfFields=clazz.getDeclaredFields();

        //Jika field ada di kelas ini, kembalikan field tersebut.
        for(Field field : selfFields){
            if(field.getName().equals(fieldName)){
                return field;
            }
        }

        //Jika tidak, cari field di kelas induk dan kembalikan jika ditemukan.
        Class<?> superClazz=clazz.getSuperclass();
        if(superClazz!=null  &&  superClazz !=Object.class){
            return getFieldByName(fieldName, superClazz);
        }

        //Jika field tidak ada di kelas ini maupun di kelas induk, kembalikan null.
        return null;
    }



/**
     * @MethodName  : getFieldValueByNameSequence
     * @Description :
     * Ambil nilai properti berdasarkan nama properti dengan atau tanpa jalur.
     * Menerima nama properti sederhana seperti userName maupun nama berjalur seperti student.department.name.
     *
     * @param fieldNameSequence  Nama properti dengan jalur atau nama properti sederhana
     * @param o Objek
     * @return  Nilai properti
     * @throws Exception
*/


    private static  Object getFieldValueByNameSequence(String fieldNameSequence, Object o) throws Exception{

        Object value=null;

        //Pecah fieldNameSequence.
        String[] attributes=fieldNameSequence.split("\\.");
        if(attributes.length==1){
            value=getFieldValueByName(fieldNameSequence, o);
        }else{
            //Ambil objek properti berdasarkan nama properti.
            Object fieldObj=getFieldValueByName(attributes[0], o);
            String subFieldNameSequence=fieldNameSequence.substring(fieldNameSequence.indexOf(".")+1);
            value=getFieldValueByNameSequence(subFieldNameSequence, fieldObj);
        }
        return value;

    }


/**
     * @MethodName  : setFieldValueByName
     * @Description : Tetapkan nilai field pada objek berdasarkan nama field.
     * @param fieldName  Nama field
     * @param fieldValue    Nilai field
     * @param o Objek
*/


    private static void setFieldValueByName(String fieldName,Object fieldValue,Object o) throws Exception{

        Field field=getFieldByName(fieldName, o.getClass());
        if(field!=null){
            field.setAccessible(true);
            //Ambil tipe field.
            Class<?> fieldType = field.getType();

            //Tetapkan nilai field sesuai tipenya.
            if (String.class == fieldType) {
                field.set(o, String.valueOf(fieldValue));
            } else if ((Integer.TYPE == fieldType)
                    || (Integer.class == fieldType)) {
                field.set(o, Integer.parseInt(fieldValue.toString()));
            } else if ((Long.TYPE == fieldType)
                    || (Long.class == fieldType)) {
                field.set(o, Long.valueOf(fieldValue.toString()));
            } else if ((Float.TYPE == fieldType)
                    || (Float.class == fieldType)) {
                field.set(o, Float.valueOf(fieldValue.toString()));
            } else if ((Short.TYPE == fieldType)
                    || (Short.class == fieldType)) {
                field.set(o, Short.valueOf(fieldValue.toString()));
            } else if ((Double.TYPE == fieldType)
                    || (Double.class == fieldType)) {
                field.set(o, Double.valueOf(fieldValue.toString()));
            } else if (Character.TYPE == fieldType) {
                if ((fieldValue!= null) && (fieldValue.toString().length() > 0)) {
                    field.set(o, Character
                            .valueOf(fieldValue.toString().charAt(0)));
                }
            }else if(Date.class==fieldType){
                field.set(o, new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(fieldValue.toString()));
            }else{
                field.set(o, fieldValue);
            }
        }else{
            throw new ExcelImportException(o.getClass().getSimpleName() + " tidak memiliki atribut bernama "+fieldName);
        }
    }


/**
     * @MethodName  : setColumnAutoSize
     * @Description : Sesuaikan lebar kolom lembar kerja secara otomatis dan tebalkan baris pertama.
     * @param ws

*/

    private static void setColumnAutoSize(WritableSheet ws,int extraWith){
        //Ambil lebar sel terlebar di kolom ini.
        for(int i=0;i<ws.getColumns();i++){
            int colWith=0;
            for(int j=0;j<ws.getRows();j++){
                String content=ws.getCell(i,j).getContents().toString();
                int cellWith=content.length();
                if(colWith<cellWith){
                    colWith=cellWith;
                }
            }
            //Atur lebar sel menjadi lebar maksimum + lebar tambahan.
            ws.setColumnView(i, colWith+extraWith);
        }

    }

/**
     * @MethodName  : fillSheet
     * @Description : Isi lembar kerja dengan data.
     * @param sheet     Lembar kerja
     * @param list  Sumber data
     * @param fieldMap Map pemetaan field berbahasa Mandarin dan Inggris
     * @param firstIndex    Indeks awal
     * @param lastIndex Indeks akhir
*/


    private static <T> void fillSheet(
            WritableSheet sheet,
            List<T> list,
            LinkedHashMap<String,String> fieldMap,
            int firstIndex,
            int lastIndex
    )throws Exception{

        //Definisikan array untuk menyimpan nama field berbahasa Inggris dan Mandarin.
        String[] enFields=new String[fieldMap.size()];
        String[] cnFields=new String[fieldMap.size()];

        //Isi array.
        int count=0;
        for(Map.Entry<String,String> entry:fieldMap.entrySet()){
            enFields[count]=entry.getKey();
            cnFields[count]=entry.getValue();
            count++;
        }
        //Isi judul kolom.
        for(int i=0;i<cnFields.length;i++){
            Label label=new Label(i,0,cnFields[i]);
            sheet.addCell(label);
        }

        //Isi data.
        int rowNo=1;
        for(int index=firstIndex;index<=lastIndex;index++){
            //Ambil satu objek.
            T item=list.get(index);
            for(int i=0;i<enFields.length;i++){
                Object objValue=getFieldValueByNameSequence(enFields[i], item);
                String fieldValue=objValue==null ? "" : objValue.toString();
                Label label =new Label(i,rowNo,fieldValue);
                sheet.addCell(label);
            }

            rowNo++;
        }

        //Sesuaikan lebar kolom secara otomatis.
        setColumnAutoSize(sheet, 5);
    }

    private static <T> void fillSheet(
            WritableSheet sheet,
            List<T> list,
            Field[] fields ,
            int firstIndex,
            int lastIndex
    )throws Exception{

        //Isi judul kolom.
        int j = 0 ;
        for(int i=0;i<fields.length;i++){
            if(fields[i].getAnnotation(Excel.class)==null) {
                continue ;
            }
            Label label=new Label(j,0,fields[i].getAnnotation(Excel.class).name());
            sheet.addCell(label);
            j++ ;
        }

        //Isi data.
        int rowNo=1;
        for(int index=firstIndex;index<=lastIndex;index++){
            //Ambil satu objek.
            T item=list.get(index);
            int k = 0 ;
            for(int i=0;i<fields.length;i++){
                if(fields[i].getAnnotation(Excel.class)==null) {
                    continue ;
                }
                Object objValue=getFieldValueByNameSequence(fields[i].getName(), item);
                String fieldValue=objValue==null ? "" : objValue.toString();
                Label label =new Label(k,rowNo,fieldValue);
                sheet.addCell(label);
                k++ ;
            }

            rowNo++;
        }

        //Sesuaikan lebar kolom secara otomatis.
        setColumnAutoSize(sheet, 5);
    }

    public static void main(String[] args) {
        Field[] fields = MemberWallet.class.getFields();
        System.out.println(fields.length);
    }

}
