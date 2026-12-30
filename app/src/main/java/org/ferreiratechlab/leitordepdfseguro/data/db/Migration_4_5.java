package org.ferreiratechlab.leitordepdfseguro.data.db;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Apaga o nome original dos PDFs, que continuava em texto puro na coluna filename mesmo nas
 * linhas cujo title já tinha sido criptografado (metadataVersion == 2). A coluna não é lida em
 * lugar nenhum; o esquema não muda.
 */
public class Migration_4_5 extends Migration {

    public Migration_4_5() {
        super(4, 5);
    }

    @Override
    public void migrate(@NonNull SupportSQLiteDatabase database) {
        database.execSQL("UPDATE Pdf SET filename = NULL");
    }
}
