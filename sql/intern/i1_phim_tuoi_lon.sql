-- I1. Phim dành cho khán giả từ 16 tuổi
SELECT m.title        AS title,
       m.age_rating   AS age_rating,
       m.duration_min AS duration_min
FROM movies m
WHERE m.age_rating IN ('T16', 'T18')
ORDER BY m.age_rating DESC, m.title ASC;
