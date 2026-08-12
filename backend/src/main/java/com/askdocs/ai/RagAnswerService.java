package com.askdocs.ai;

import java.util.UUID;

public interface RagAnswerService {

    AnswerResult answer(UUID documentId, String question);
}
